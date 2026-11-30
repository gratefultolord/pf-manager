package io.github.gratefultolord.finance.infrastructure.exchange;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.Wallet;

final class WalletCsv {
    private static final String VERSION = "1";
    private static final CSVFormat CSV = CSVFormat.RFC4180;
    private static final int MAX_NUMBER_LENGTH = 10_000;
    private static final Pattern DECIMAL =
            Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][+-]?[0-9]+)?");
    private static final List<String> HEADER =
            List.of("schemaVersion", "recordType", "id", "categoryId", "name", "type", "amount", "limit", "createdAt");

    private WalletCsv() {
    }

    static String encode(Wallet wallet) {
        StringBuilder text = new StringBuilder();
        try (CSVPrinter csv = new CSVPrinter(text, CSV)) {
            csv.printRecord(HEADER);
            csv.printRecord(VERSION, "WALLET", wallet.getId(), "", "", "", "", "", "");
            var categories = wallet.getCategories().values().stream().sorted(Comparator.comparing(Category::getId)).toList();
            for (Category category : categories) {
                csv.printRecord(VERSION, "CATEGORY", category.getId(), "", category.getName(), category.getType(), "", "", "");
            }
            for (Transaction transaction : wallet.getTransactions()) {
                csv.printRecord(VERSION, "TRANSACTION", transaction.getId(), transaction.getCategoryId(), "",
                        transaction.getType(), token(transaction.getAmount()), "", transaction.getCreatedAt());
            }
            var budgets = wallet.getBudgets().values().stream().sorted(Comparator.comparing(Budget::getCategoryId)).toList();
            for (Budget budget : budgets) {
                csv.printRecord(VERSION, "BUDGET", "", budget.getCategoryId(), "", "", "", token(budget.getLimit()), "");
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error); // StringBuilder cannot fail writing.
        }
        return text.toString();
    }

    static Wallet decode(String text) {
        validateRecordSyntax(text);
        try (CSVParser csv = CSVParser.builder().setReader(new StringReader(text)).setFormat(CSV).get()) {
            return restore(csv.iterator());
        } catch (IOException | UncheckedIOException error) {
            throw new DataExchangeException("Некорректный формат CSV.");
        }
    }

    private static Wallet restore(Iterator<CSVRecord> rows) {
        if (!rows.hasNext() || !rows.next().toList().equals(HEADER) || !rows.hasNext()) {
            throw new DataExchangeException("Некорректный заголовок CSV или отсутствует строка WALLET.");
        }
        CSVRecord metadata = rows.next();
        requireShape(metadata, "WALLET", 2);
        Wallet wallet = new Wallet(uuid(metadata, 2));
        List<Row<Transaction>> transactions = new ArrayList<>();
        List<Row<Budget>> budgets = new ArrayList<>();
        while (rows.hasNext()) {
            CSVRecord row = rows.next();
            checkVersion(row);
            switch (row.get(1)) {
                case "CATEGORY" -> {
                    requireShape(row, "CATEGORY", 2, 4, 5);
                    restoreCategory(wallet, row);
                }
                case "TRANSACTION" -> {
                    requireShape(row, "TRANSACTION", 2, 3, 5, 6, 8);
                    transactions.add(new Row<>(row.getRecordNumber(), transaction(row)));
                }
                case "BUDGET" -> {
                    requireShape(row, "BUDGET", 3, 7);
                    budgets.add(new Row<>(row.getRecordNumber(), budget(row)));
                }
                default -> throw invalid(row, "неизвестный тип записи или повторная строка WALLET");
            }
        }
        for (Row<Transaction> row : transactions) {
            try {
                wallet.addTransaction(row.value());
            } catch (IllegalArgumentException error) {
                throw invalid(row.number(), "нарушены правила транзакций или связей с категориями");
            }
        }
        for (Row<Budget> row : budgets) {
            restoreBudget(wallet, row);
        }
        return wallet;
    }

    // Reject bare quotes and over-wide records before Commons CSV allocates their cells.
    private static void validateRecordSyntax(String text) {
        CsvField state = CsvField.START;
        int columns = 1;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (state == CsvField.QUOTED) {
                if (current == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        i++;
                    } else {
                        state = CsvField.CLOSED;
                    }
                }
                continue;
            }
            switch (current) {
                case '"' -> {
                    if (state != CsvField.START) {
                        throw malformedRecord();
                    }
                    state = CsvField.QUOTED;
                }
                case ',' -> {
                    if (++columns > HEADER.size()) {
                        throw malformedRecord();
                    }
                    state = CsvField.START;
                }
                case '\r', '\n' -> {
                    columns = 1;
                    state = CsvField.START;
                }
                default -> {
                    if (state == CsvField.CLOSED) {
                        throw malformedRecord();
                    }
                    state = CsvField.UNQUOTED;
                }
            }
        }
        if (state == CsvField.QUOTED) {
            throw malformedRecord();
        }
    }

    private enum CsvField { START, UNQUOTED, QUOTED, CLOSED }

    private static DataExchangeException malformedRecord() {
        return new DataExchangeException("Некорректный формат CSV: проверьте кавычки и число полей.");
    }

    private static void restoreCategory(Wallet wallet, CSVRecord row) {
        UUID id = uuid(row, 2);
        TransactionType type = type(row);
        try {
            wallet.addCategory(new Category(id, row.get(4), type));
        } catch (IllegalArgumentException error) {
            throw invalid(row, "нарушены правила категорий");
        }
    }

    private static Transaction transaction(CSVRecord row) {
        UUID id = uuid(row, 2);
        UUID categoryId = uuid(row, 3);
        TransactionType type = type(row);
        BigDecimal amount = decimal(row, 6);
        LocalDateTime createdAt;
        try {
            createdAt = LocalDateTime.parse(row.get(8));
        } catch (DateTimeParseException error) {
            throw invalid(row, "некорректная ISO-дата транзакции");
        }
        try {
            return new Transaction(id, amount, type, categoryId, createdAt);
        } catch (IllegalArgumentException error) {
            throw invalid(row, "нарушены правила транзакций или связей с категориями");
        }
    }

    private static Budget budget(CSVRecord row) {
        UUID categoryId = uuid(row, 3);
        BigDecimal limit = decimal(row, 7);
        try {
            return new Budget(categoryId, limit);
        } catch (IllegalArgumentException error) {
            throw invalid(row, "нарушены правила бюджетов");
        }
    }

    private static void restoreBudget(Wallet wallet, Row<Budget> row) {
        Budget budget = row.value();
        UUID categoryId = budget.getCategoryId();
        try {
            if (wallet.findBudgetByCategoryId(categoryId).isPresent()) {
                throw invalid(row.number(), "повторный бюджет");
            }
            wallet.setBudget(categoryId, budget.getLimit());
        } catch (IllegalArgumentException error) {
            throw invalid(row.number(), "нарушены правила бюджетов или связей с категориями");
        }
    }

    private static void checkVersion(CSVRecord row) {
        if (row.size() != HEADER.size()) {
            throw invalid(row, "некорректное число полей");
        }
        if (!VERSION.equals(row.get(0))) {
            throw invalid(row, "неподдерживаемая версия формата");
        }
    }

    private static void requireShape(CSVRecord row, String type, int... populated) {
        checkVersion(row);
        if (!type.equals(row.get(1))) {
            throw invalid(row, "ожидалась запись " + type);
        }
        int index = 0;
        for (int column = 2; column < HEADER.size(); column++) {
            boolean required = index < populated.length && populated[index] == column;
            if (required == row.get(column).isEmpty()) {
                throw invalid(row, "некорректное поле " + HEADER.get(column));
            }
            if (required) {
                index++;
            }
        }
    }

    private static UUID uuid(CSVRecord row, int column) {
        String value = row.get(column);
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Diagnostics do not echo user-supplied contents.
        }
        throw invalid(row, "некорректный UUID в поле " + HEADER.get(column));
    }

    private static TransactionType type(CSVRecord row) {
        try {
            return TransactionType.valueOf(row.get(5));
        } catch (IllegalArgumentException error) {
            throw invalid(row, "неизвестный тип операции");
        }
    }

    private static BigDecimal decimal(CSVRecord row, int column) {
        String value = row.get(column);
        if (value.length() > MAX_NUMBER_LENGTH) {
            throw invalid(row, "превышено ограничение длины числового поля");
        }
        if (!DECIMAL.matcher(value).matches()) {
            throw invalid(row, "некорректная денежная сумма");
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException error) {
            throw invalid(row, "некорректная денежная сумма");
        }
    }

    private static String token(BigDecimal amount) {
        String token = amount.toString();
        if (token.length() > MAX_NUMBER_LENGTH) {
            throw new DataExchangeException("Превышено ограничение длины числового поля CSV.");
        }
        return token;
    }

    private static DataExchangeException invalid(CSVRecord row, String problem) {
        return invalid(row.getRecordNumber(), problem);
    }

    private static DataExchangeException invalid(long row, String problem) {
        return new DataExchangeException("Запись CSV " + row + " — " + problem + ".");
    }

    private record Row<T>(long number, T value) { }
}

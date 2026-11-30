package io.github.gratefultolord.finance.infrastructure.exchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialReport;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.infrastructure.storage.JsonWalletStorage;

import static io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format.CSV;
import static io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format.JSON;
import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileDataExchangeTest {
    private static final String HEADER = "schemaVersion,recordType,id,categoryId,name,type,amount,limit,createdAt";
    private static final UUID WALLET = new UUID(0, 1);
    private static final UUID FOOD = new UUID(0, 2);
    private static final UUID SALARY = new UUID(0, 3);
    private static final UUID HEALTH = new UUID(0, 4);
    private static final UUID EXPENSE_ID = new UUID(0, 5);
    private static final LocalDateTime TIME = LocalDateTime.parse("2026-11-30T12:30:01.123456789");

    @TempDir
    Path root;

    @ParameterizedTest
    @EnumSource(Format.class)
    void shouldRoundTripEmptyWallet(Format format) {
        FileDataExchange exchange = files();
        Path file = root.resolve("wallet");
        Wallet original = new Wallet(WALLET);

        exchange.writeWallet(file, format, original, false);

        assertWallet(original, exchange.readWallet(file, format));
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void shouldRoundTripPopulatedWalletThroughBothFormats(Format first) throws IOException {
        FileDataExchange exchange = files();
        Format second = first == JSON ? CSV : JSON;
        Wallet original = example();
        Path input = root.resolve("first");
        Path output = root.resolve("second");
        exchange.writeWallet(input, first, original, false);

        Wallet imported = exchange.readWallet(input, first);
        exchange.validateStorable(imported, input);
        assertWallet(original, imported);
        exchange.writeWallet(output, second, imported, false);
        assertWallet(original, exchange.readWallet(output, second));
        assertEquals(new BigDecimal("-393.250000000000000001"), imported.getBalance());
        assertEquals(new BigDecimal("-5373.250000000000000001"), imported.getRemainingBudget(FOOD));
        assertEquals(new BigDecimal("1000"), imported.getRemainingBudget(HEALTH));

        Path json = first == JSON ? input : output;
        Path csv = first == CSV ? input : output;
        assertTrue(Files.readString(json).contains("pf-manager-wallet"));
        assertTrue(Files.readString(json).contains("walletId"));
        assertTrue(Files.readString(csv).contains("\"Дом, \"\"ремонт\"\"\nкомната\""));
        assertTrue(Files.readString(csv).contains("=формула"));
        for (String secret : new String[]{"passwordHash", "username", "CURRENT", "wallets", "totalIncome"}) {
            assertFalse(Files.readString(json).contains(secret));
            assertFalse(Files.readString(csv).contains(secret));
        }
    }

    @ParameterizedTest
    @MethodSource("badDocuments")
    void shouldRejectInvalidDocuments(Format format, UnaryOperator<String> corrupt, String diagnosis) throws IOException {
        FileDataExchange exchange = files();
        Path file = root.resolve("wallet");
        exchange.writeWallet(file, format, example(), false);
        Files.writeString(file, corrupt.apply(Files.readString(file)));
        DataExchangeException error = assertThrows(DataExchangeException.class, () -> exchange.readWallet(file, format));
        assertTrue(error.getMessage().contains(diagnosis), error::getMessage);
        assertFalse(error.getMessage().contains("secret-contents"));
    }

    static Stream<Arguments> badDocuments() {
        return Stream.of(
                bad(JSON, text -> "{secret-contents", "invalid JSON"),
                bad(JSON, text -> text.replace("\"schemaVersion\" : 1", "\"schemaVersion\" : 2"), "Unsupported schema version"),
                bad(JSON, text -> text.replace("pf-manager-wallet", "wrong-format"), "expected format"),
                bad(JSON, text -> text.replace("\"format\" :", "\"extra\" : 1, \"format\" :"), "unexpected JSON field"),
                bad(JSON, text -> text.replace("\"format\" :", "\"format\" : 1, \"format\" :"), "invalid JSON"),
                bad(JSON, text -> text + "{}", "invalid JSON"),
                bad(JSON, text -> text.replace("\"amount\" : 5000.00", "\"amount\" : \"5000.00\""), "must be a JSON number"),
                bad(JSON, text -> text.replace("\"createdAt\" : \"" + TIME + "\"", "\"createdAt\" : null"), "missing or null"),
                bad(JSON, text -> text.replace(TIME.toString(), "invalid"), "ISO-8601"),
                bad(JSON, text -> text.replace("\"limit\" : 2E+1", "\"limit\" : -1"), "invariant"),
                bad(JSON, text -> text.replace("\"categoryId\" : \"" + FOOD + "\"", "\"categoryId\" : \"" + WALLET + "\""), "invariant"),
                bad(JSON, text -> text.replace(FOOD.toString(), SALARY.toString()), "duplicate category"),
                bad(CSV, text -> text.replace("1,WALLET", "2,WALLET"), "неподдерживаемая версия"),
                bad(CSV, text -> text.replace(HEADER, "recordType,id"), "заголовок"),
                bad(CSV, text -> text.replace("1,WALLET," + WALLET + ",,,,,,\r\n", ""), "WALLET"),
                bad(CSV, text -> text + "1,WALLET," + WALLET + ",,,,,,\r\n", "повторная строка WALLET"),
                bad(CSV, text -> text.replace("1,TRANSACTION", "1,OTHER"), "неизвестный тип"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",INCOME,5000.00,9,"), "поле limit"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",INCOME,,,"),
                        "поле amount"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",INCOME,0,,"), "правила транзакций"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",EXPENSE,5000.00,,"), "правила транзакций"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",0,5000.00,,"), "неизвестный тип операции"),
                bad(CSV, text -> text.replace(",INCOME,5000.00,,", ",INCOME,NaN,,"), "денежная сумма"),
                bad(CSV, text -> text.replace(TIME.toString(), "invalid"), "ISO-дата"),
                bad(CSV, text -> text.replace(WALLET.toString(), "1-1-1-1-1"), "некорректный UUID"),
                bad(CSV, text -> text.replace("," + FOOD + ",,EXPENSE,", "," + WALLET + ",,EXPENSE,"), "правила транзакций"),
                bad(CSV, text -> text.replace(FOOD.toString(), SALARY.toString()), "правила категорий"),
                bad(CSV, text -> text + "1,BUDGET,," + FOOD + ",,,,12,\r\n", "повторный бюджет"),
                bad(CSV, text -> text + "1,BUDGET,," + SALARY + ",,,,12,\r\n", "правила бюджетов"),
                bad(CSV, text -> text.replace(",,,,1E+3,", ",,,,0,"), "правила бюджетов"),
                bad(CSV, text -> text + "1,TRANSACTION," + EXPENSE_ID + "," + FOOD + ",,EXPENSE,10,," + TIME + "\r\n",
                        "правила транзакций"),
                bad(CSV, text -> text.replace(",=формула,", ",форму\"ла,"), "формат CSV"),
                bad(CSV, text -> text.replace(",=формула,", ",\"формула\"лишнее,"), "формат CSV"),
                bad(CSV, text -> text + ",,,,,,,,,,", "формат CSV"),
                bad(CSV, text -> text + "\"secret-contents", "формат CSV"));
    }

    @Test
    void shouldRejectInternalWalletSchemaAndReportAbsentAndUnreadableInputDistinctly() throws IOException {
        FileDataExchange exchange = files();
        Path storage = root.resolve("persistent");
        new JsonWalletStorage(storage).save(example());
        assertThrows(DataExchangeException.class, () -> exchange.readWallet(storage.resolve(WALLET + ".json"), JSON));

        Path absent = root.resolve("missing");
        assertTrue(assertThrows(DataExchangeException.class, () -> exchange.readWallet(absent, CSV))
                .getMessage().contains("не найден"));
        assertTrue(assertThrows(DataExchangeException.class, () -> exchange.readWallet(Files.createDirectory(absent), JSON))
                .getMessage().contains("обычным файлом"));
        Path bytes = Files.write(root.resolve("invalid-encoding"), new byte[]{(byte) 0xff});
        assertTrue(assertThrows(DataExchangeException.class, () -> exchange.readWallet(bytes, CSV))
                .getMessage().contains("UTF-8"));
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void shouldRejectOversizedInput(Format format) throws IOException {
        Path input = root.resolve("large");
        try (FileChannel channel = FileChannel.open(input, CREATE_NEW, WRITE)) {
            channel.position(16L * 1024 * 1024);
            channel.write(ByteBuffer.wrap(new byte[]{1}));
        }
        assertThrows(DataExchangeException.class, () -> files().readWallet(input, format));
    }

    @Test
    void shouldKeepOldExportOnSerializationAndWriteFailures() throws IOException {
        FileDataExchange exchange = files();
        Path target = Files.writeString(root.resolve("backup.json"), "old backup");
        Wallet invalid = example();
        invalid.setBudget(FOOD, new BigDecimal("1E+10001"));

        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(target, JSON, invalid, true));
        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(target, JSON, example(), false));
        assertEquals("old backup", Files.readString(target));
        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(target.resolve("child"), JSON, example(), true));
        assertEquals("old backup", Files.readString(target));
    }

    @Test
    void shouldKeepOldReportIfExpandedMoneyValuesExceedTheFileLimit() throws IOException {
        var large = new BigDecimal("1E+10000");
        var budget = new BudgetSummary(FOOD, "Еда", large, BigDecimal.ZERO, large);
        var summary = new FinanceSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        var report = new FinancialReport(TransactionFilter.all(), summary, List.of(), Set.of(), BigDecimal.ZERO,
                Collections.nCopies(900, budget), List.of());
        Path target = Files.writeString(root.resolve("report.txt"), "old report");

        DataExchangeException error = assertThrows(DataExchangeException.class,
                () -> files().writeReport(target, report, true));
        assertTrue(error.getMessage().contains("Размер отчёта"));
        assertEquals("old report", Files.readString(target));
    }

    @Test
    void shouldProtectStorageAndPathsResolvedThroughSymlinks() throws IOException {
        Path data = root.resolve("data");
        Path generation = Files.createDirectories(data.resolve("generations/one"));
        Path pointer = Files.writeString(data.resolve("CURRENT"), "old pointer");
        Path lock = Files.writeString(data.resolve(".lock"), "old lock");
        Path wallet = Files.writeString(generation.resolve("wallet.json"), "old wallet");
        FileDataExchange exchange = files();

        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(pointer, JSON, example(), true));
        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(lock, CSV, example(), true));
        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(generation.resolve("../one/wallet.json"), JSON,
                example(), true));

        Path alias = root.resolve("alias");
        Path linkedWallet = root.resolve("backup.json");
        Path linkedGeneration = root.resolve("generation-link");
        try {
            Files.createSymbolicLink(alias, data);
            Files.createSymbolicLink(linkedWallet, wallet);
            Files.createSymbolicLink(linkedGeneration, generation);
        } catch (IOException | UnsupportedOperationException error) {
            Assumptions.assumeTrue(false, "Symbolic links unavailable");
        }
        assertThrows(DataExchangeException.class, () -> exchange.outputExists(alias.resolve("CURRENT")));
        assertThrows(DataExchangeException.class, () -> exchange.writeWallet(linkedWallet, JSON, example(), true));
        assertThrows(DataExchangeException.class, () -> exchange.outputExists(alias.resolve("generations/new.txt")));
        assertThrows(DataExchangeException.class, () -> exchange.outputExists(linkedGeneration.resolve("../../CURRENT")));
        assertEquals("old pointer", Files.readString(pointer));
        assertEquals("old lock", Files.readString(lock));
        assertEquals("old wallet", Files.readString(wallet));
    }

    @Test
    void shouldReplaceOnlyExternalHardLinkEntriesWithoutWritingToProtectedInodes() throws IOException {
        Path data = Files.createDirectory(root.resolve("data"));
        Path pointer = Files.writeString(data.resolve("CURRENT"), "old pointer");
        Path lock = Files.writeString(data.resolve(".lock"), "old lock");
        Path pointerAlias = root.resolve("pointer.json");
        Path lockAlias = root.resolve("lock.csv");
        try {
            Files.createLink(pointerAlias, pointer);
            Files.createLink(lockAlias, lock);
        } catch (UnsupportedOperationException error) {
            Assumptions.assumeTrue(false, "Hard links unavailable");
        }
        assertTrue(Files.isSameFile(pointer, pointerAlias));
        assertTrue(Files.isSameFile(lock, lockAlias));

        files().writeWallet(pointerAlias, JSON, example(), true);
        files().writeWallet(lockAlias, CSV, example(), true);

        assertFalse(Files.isSameFile(pointer, pointerAlias));
        assertFalse(Files.isSameFile(lock, lockAlias));
        assertEquals("old pointer", Files.readString(pointer));
        assertEquals("old lock", Files.readString(lock));
        assertWallet(example(), files().readWallet(pointerAlias, JSON));
        assertWallet(example(), files().readWallet(lockAlias, CSV));
    }

    private static Arguments bad(Format format, UnaryOperator<String> edit, String expected) {
        return Arguments.of(format, edit, expected);
    }

    private FileDataExchange files() {
        return new FileDataExchange(root.resolve("data"));
    }

    private static Wallet example() {
        Wallet wallet = new Wallet(WALLET);
        wallet.addCategory(new Category(FOOD, "Дом, \"ремонт\"\nкомната", EXPENSE));
        wallet.addCategory(new Category(SALARY, "Зарплата", INCOME));
        wallet.addCategory(new Category(HEALTH, "=формула", EXPENSE));
        wallet.addTransaction(new Transaction(EXPENSE_ID, new BigDecimal("5320.125000000000000001"), EXPENSE, FOOD, TIME));
        wallet.addTransaction(new Transaction(new UUID(0, 6), new BigDecimal("5000.00"), INCOME, SALARY, TIME.plusDays(2)));
        wallet.addTransaction(new Transaction(new UUID(0, 7), new BigDecimal("73.125"), EXPENSE, FOOD, TIME.minusDays(1)));
        wallet.setBudget(FOOD, new BigDecimal("2E+1"));
        wallet.setBudget(HEALTH, new BigDecimal("1E+3"));
        return wallet;
    }

    private static void assertWallet(Wallet expected, Wallet actual) {
        assertEquals(expected.getId(), actual.getId());
        assertEquals(expected.getCategories().keySet(), actual.getCategories().keySet());
        expected.getCategories().forEach((id, category) -> {
            assertEquals(category.getName(), actual.findCategoryById(id).orElseThrow().getName());
            assertEquals(category.getType(), actual.findCategoryById(id).orElseThrow().getType());
        });
        assertEquals(expected.getBudgets().keySet(), actual.getBudgets().keySet());
        expected.getBudgets().forEach((id, budget) ->
                assertEquals(budget.getLimit(), actual.findBudgetByCategoryId(id).orElseThrow().getLimit()));
        var transactions = actual.getTransactions();
        assertEquals(expected.getTransactions().size(), transactions.size());
        for (int i = 0; i < transactions.size(); i++) {
            Transaction before = expected.getTransactions().get(i);
            Transaction after = transactions.get(i);
            assertEquals(before.getId(), after.getId());
            assertEquals(before.getCategoryId(), after.getCategoryId());
            assertEquals(before.getType(), after.getType());
            assertEquals(before.getAmount(), after.getAmount());
            assertEquals(before.getCreatedAt(), after.getCreatedAt());
        }
    }
}

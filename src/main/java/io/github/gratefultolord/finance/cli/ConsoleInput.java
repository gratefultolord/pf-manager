package io.github.gratefultolord.finance.cli;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.gratefultolord.finance.core.model.TransactionType;

public final class ConsoleInput {
    private static final Pattern DECIMAL = Pattern.compile("[+]?(?:[0-9]+(?:[.,][0-9]+)?|[.,][0-9]+)");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

    private final ConsoleIO io;

    public ConsoleInput(ConsoleIO io) {
        this.io = Objects.requireNonNull(io, "io must not be null");
    }

    public String readNonBlank(String prompt) {
        while (true) {
            String value = io.readLine(prompt).strip();
            if (!value.isEmpty()) {
                return value;
            }
            io.println("Ввод не должен быть пустым.");
        }
    }

    public int readInt(String prompt, int min, int max) {
        if (min > max) {
            throw new IllegalArgumentException("Минимум должен быть не больше максимума.");
        }
        String error = "Введите целое число от " + min + " до " + max + ".";
        while (true) {
            String value = io.readLine(prompt).strip();
            try {
                int number = Integer.parseInt(value);
                if (number >= min && number <= max) {
                    return number;
                }
            } catch (NumberFormatException ignored) {
                // Неверная запись и переполнение обрабатываются одинаково.
            }
            io.println(error);
        }
    }

    public BigDecimal readPositiveAmount(String prompt) {
        while (true) {
            String value = io.readLine(prompt).strip();
            if (DECIMAL.matcher(value).matches()) {
                BigDecimal amount = new BigDecimal(value.replace(',', '.'));
                if (amount.signum() > 0) {
                    return amount;
                }
            }
            io.println("Введите положительную сумму в десятичной записи, например 1250,50.");
        }
    }

    public Optional<LocalDate> readOptionalDate(String prompt) {
        while (true) {
            String value = io.readLine(prompt).strip();
            if (value.isEmpty()) {
                return Optional.empty();
            }
            if (DATE.matcher(value).matches()) {
                try {
                    return Optional.of(LocalDate.parse(value));
                } catch (DateTimeParseException ignored) {
                    // Дата правильного формата может отсутствовать в календаре.
                }
            }
            io.println("Введите существующую дату в формате ГГГГ-ММ-ДД.");
        }
    }

    public Optional<TransactionType> readOptionalTransactionType(String prompt) {
        while (true) {
            switch (io.readLine(prompt).strip()) {
                case "", "0" -> {
                    return Optional.empty();
                }
                case "1" -> {
                    return Optional.of(TransactionType.INCOME);
                }
                case "2" -> {
                    return Optional.of(TransactionType.EXPENSE);
                }
                default -> io.println("Введите 0 (все операции), 1 (доход) или 2 (расход).");
            }
        }
    }

    public Set<String> readCategoryNames(String prompt) {
        while (true) {
            String value = io.readLine(prompt).strip();
            if (value.isEmpty()) {
                return Set.of();
            }
            Set<String> names = Arrays.stream(value.split(",", -1))
                    .map(String::strip)
                    .collect(Collectors.toSet());
            if (!names.contains("")) {
                return Set.copyOf(names);
            }
            io.println("Введите названия категорий через запятую без пустых элементов.");
        }
    }

    public boolean readConfirmation(String prompt) {
        while (true) {
            switch (io.readLine(prompt).strip().toLowerCase(Locale.ROOT)) {
                case "да", "д", "yes", "y" -> {
                    return true;
                }
                case "нет", "н", "no", "n" -> {
                    return false;
                }
                default -> io.println("Введите «да» или «нет».");
            }
        }
    }
}

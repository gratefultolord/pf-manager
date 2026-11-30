package io.github.gratefultolord.finance.cli;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.core.model.TransactionType;

final class TransactionFilterReader {
    private final ConsoleIO io;
    private final ConsoleInput input;

    TransactionFilterReader(ConsoleIO io, ConsoleInput input) {
        this.io = io;
        this.input = input;
    }

    TransactionFilter read(List<CategoryDto> categories) {
        LocalDate from;
        LocalDate to;
        while (true) {
            from = input.readOptionalDate("Начальная дата (ГГГГ-ММ-ДД или Enter): ").orElse(null);
            to = input.readOptionalDate("Конечная дата (ГГГГ-ММ-ДД или Enter): ").orElse(null);
            if (from == null || to == null || !from.isAfter(to)) {
                break;
            }
            io.println("Начальная дата не может быть позже конечной.");
        }
        TransactionType type = input.readOptionalTransactionType(
                "Тип операции (0 или Enter — все, 1 — доход, 2 — расход): ").orElse(null);
        printCategories(io, categories);
        io.println("1. Ввести названия через запятую");
        io.println("2. Ввести точные названия по одному на строку");
        int mode = input.readInt("Режим ввода категорий: ", 1, 2);
        Set<String> names = mode == 1
                ? input.readCategoryNames("Названия категорий через запятую (Enter — все): ")
                : readExactCategoryNames();
        return new TransactionFilter(from, to, type, names);
    }

    private Set<String> readExactCategoryNames() {
        Set<String> names = new HashSet<>();
        while (true) {
            String name = io.readLine("Точное название категории (Enter — завершить ввод): ").strip();
            if (name.isEmpty()) {
                return names;
            }
            names.add(name);
        }
    }

    static void printCategories(ConsoleIO io, List<CategoryDto> categories) {
        if (categories.isEmpty()) {
            io.println("Категорий пока нет.");
            return;
        }
        for (CategoryDto category : categories) {
            io.println(categoryLabel(category));
        }
    }

    static String categoryLabel(CategoryDto category) {
        return category.name() + " | " + ConsoleFormatter.formatTransactionType(category.type());
    }
}

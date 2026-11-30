package io.github.gratefultolord.finance.application.dto;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import io.github.gratefultolord.finance.core.model.TransactionType;

/** Criteria for selecting transactions using inclusive calendar dates. */
public record TransactionFilter(LocalDate from, LocalDate to, TransactionType type, Set<String> categoryNames) {
    public TransactionFilter {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }
        Objects.requireNonNull(categoryNames, "categoryNames must not be null");

        Set<String> normalizedNames = new HashSet<>();
        for (String categoryName : categoryNames) {
            String normalizedName = Objects.requireNonNull(categoryName, "category name must not be null").strip();
            if (normalizedName.isEmpty()) {
                throw new IllegalArgumentException("category name must not be blank");
            }
            normalizedNames.add(normalizedName);
        }
        categoryNames = Set.copyOf(normalizedNames);
    }

    public static TransactionFilter all() {
        return new TransactionFilter(null, null, null, Set.of());
    }
}

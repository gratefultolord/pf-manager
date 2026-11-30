package io.github.gratefultolord.finance.application.dto;

import java.util.Objects;
import java.util.Set;

public record StatisticsResult<T>(T data, Set<String> missingCategoryNames) {
    public StatisticsResult {
        Objects.requireNonNull(data, "data must not be null");
        missingCategoryNames = Set.copyOf(Objects.requireNonNull(missingCategoryNames,
                "missingCategoryNames must not be null"));
        for (String name : missingCategoryNames) {
            if (name.isBlank()) {
                throw new IllegalArgumentException("missing category name must not be blank");
            }
        }
    }

    public boolean hasMissingCategories() {
        return !missingCategoryNames.isEmpty();
    }
}

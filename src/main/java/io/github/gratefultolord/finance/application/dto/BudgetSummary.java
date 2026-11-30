package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public record BudgetSummary(UUID categoryId, String categoryName, BigDecimal limit, BigDecimal spent,
                            BigDecimal remaining) {
    public BudgetSummary {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(categoryName, "categoryName must not be null");
        Objects.requireNonNull(limit, "limit must not be null");
        Objects.requireNonNull(spent, "spent must not be null");
        Objects.requireNonNull(remaining, "remaining must not be null");

        if (categoryName.isBlank()) {
            throw new IllegalArgumentException("categoryName must not be blank");
        }
        if (limit.signum() <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        if (spent.signum() < 0) {
            throw new IllegalArgumentException("spent must not be negative");
        }
        if (limit.subtract(spent).compareTo(remaining) != 0) {
            throw new IllegalArgumentException("remaining must equal limit minus spent");
        }
    }
}

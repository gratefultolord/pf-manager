package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.Budget;

public record BudgetDto(UUID categoryId, BigDecimal limit) {
    public BudgetDto {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(limit, "limit must not be null");
        if (limit.signum() <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
    }

    public static BudgetDto fromBudget(Budget budget) {
        Objects.requireNonNull(budget, "budget must not be null");
        return new BudgetDto(budget.getCategoryId(), budget.getLimit());
    }
}

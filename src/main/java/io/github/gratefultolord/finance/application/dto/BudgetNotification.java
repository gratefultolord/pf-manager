package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.BudgetStatus;

public record BudgetNotification(UUID categoryId, String categoryName, BigDecimal limit, BigDecimal spent,
                                 BudgetStatus status) implements FinancialNotification {
    public BudgetNotification {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(categoryName, "categoryName must not be null");
        Objects.requireNonNull(status, "status must not be null");

        BudgetStatus evaluatedStatus = BudgetStatus.evaluate(limit, spent);
        if (categoryName.isBlank()) {
            throw new IllegalArgumentException("categoryName must not be blank");
        }
        if (status == BudgetStatus.NORMAL) {
            throw new IllegalArgumentException("status must not be NORMAL");
        }
        if (status != evaluatedStatus) {
            throw new IllegalArgumentException("status must match limit and spent");
        }
    }

    public BigDecimal remaining() {
        return limit.subtract(spent);
    }

    public static Optional<BudgetNotification> fromSummary(BudgetSummary summary) {
        Objects.requireNonNull(summary, "summary must not be null");
        BudgetStatus status = BudgetStatus.evaluate(summary.limit(), summary.spent());
        if (status == BudgetStatus.NORMAL) {
            return Optional.empty();
        }
        return Optional.of(new BudgetNotification(summary.categoryId(), summary.categoryName(),
                summary.limit(), summary.spent(), status));
    }
}

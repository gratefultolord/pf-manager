package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.Objects;

public enum BudgetStatus {
    NORMAL,
    APPROACHING_LIMIT,
    LIMIT_REACHED,
    LIMIT_EXCEEDED;

    private static final BigDecimal WARNING_THRESHOLD = new BigDecimal("0.8");

    public static BudgetStatus evaluate(BigDecimal limit, BigDecimal spent) {
        Objects.requireNonNull(limit, "limit must not be null");
        Objects.requireNonNull(spent, "spent must not be null");
        if (limit.signum() <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        if (spent.signum() < 0) {
            throw new IllegalArgumentException("spent must not be negative");
        }

        int limitComparison = spent.compareTo(limit);
        if (limitComparison > 0) {
            return LIMIT_EXCEEDED;
        }
        if (limitComparison == 0) {
            return LIMIT_REACHED;
        }
        if (spent.compareTo(limit.multiply(WARNING_THRESHOLD)) >= 0) {
            return APPROACHING_LIMIT;
        }
        return NORMAL;
    }
}

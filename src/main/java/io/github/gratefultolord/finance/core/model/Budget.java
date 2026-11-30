package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public final class Budget {
    private final UUID categoryId;
    private BigDecimal limit;

    public Budget(UUID categoryId, BigDecimal limit) {
        this.categoryId = Objects.requireNonNull(categoryId, "categoryId must not be null");
        this.limit = validateLimit(limit);
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public BigDecimal getLimit() {
        return limit;
    }

    public void updateLimit(BigDecimal limit) {
        this.limit = validateLimit(limit);
    }

    private static BigDecimal validateLimit(BigDecimal limit) {
        Objects.requireNonNull(limit, "limit must not be null");
        if (limit.signum() <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return limit;
    }
}

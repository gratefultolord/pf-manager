package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.TransactionType;

public record CategoryStatistics(UUID categoryId, String categoryName, TransactionType type, BigDecimal totalAmount) {
    public CategoryStatistics {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(categoryName, "categoryName must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(totalAmount, "totalAmount must not be null");

        if (categoryName.isBlank()) {
            throw new IllegalArgumentException("categoryName must not be blank");
        }
        if (totalAmount.signum() < 0) {
            throw new IllegalArgumentException("totalAmount must not be negative");
        }
    }
}

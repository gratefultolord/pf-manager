package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public final class Transaction {
    private final UUID id;
    private final BigDecimal amount;
    private final TransactionType type;
    private final UUID categoryId;
    private final LocalDateTime createdAt;

    public Transaction(UUID id, BigDecimal amount, TransactionType type, UUID categoryId, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.amount = Objects.requireNonNull(amount, "amount must not be null");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.categoryId = Objects.requireNonNull(categoryId, "categoryId must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static Transaction create(BigDecimal amount, TransactionType type, UUID categoryId) {
        return new Transaction(UUID.randomUUID(), amount, type, categoryId, LocalDateTime.now());
    }

    public UUID getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public TransactionType getType() {
        return type;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}

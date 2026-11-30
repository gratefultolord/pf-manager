package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.User;

/** Details visible to the sender after both wallet changes are applied in memory. */
public record TransferResult(String senderUsername, String recipientUsername, BigDecimal amount,
                             UUID outgoingTransactionId, UUID incomingTransactionId,
                             LocalDateTime createdAt, BigDecimal senderBalance) {
    public TransferResult {
        senderUsername = User.normalizeUsername(senderUsername);
        recipientUsername = User.normalizeUsername(recipientUsername);
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(outgoingTransactionId, "outgoingTransactionId must not be null");
        Objects.requireNonNull(incomingTransactionId, "incomingTransactionId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(senderBalance, "senderBalance must not be null");
        if (senderUsername.equals(recipientUsername)) {
            throw new IllegalArgumentException("sender and recipient must differ");
        }
        if (outgoingTransactionId.equals(incomingTransactionId)) {
            throw new IllegalArgumentException("transaction IDs must differ");
        }
        if (amount.signum() <= 0 || senderBalance.signum() < 0) {
            throw new IllegalArgumentException("amount must be positive and sender balance non-negative");
        }
    }
}

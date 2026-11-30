package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

import io.github.gratefultolord.finance.core.model.BalanceStatus;

public record BalanceNotification(BigDecimal balance, BalanceStatus status) implements FinancialNotification {
    public BalanceNotification {
        Objects.requireNonNull(status, "status must not be null");

        BalanceStatus evaluatedStatus = BalanceStatus.evaluate(balance);
        if (status == BalanceStatus.POSITIVE) {
            throw new IllegalArgumentException("status must not be POSITIVE");
        }
        if (status != evaluatedStatus) {
            throw new IllegalArgumentException("status must match balance");
        }
    }

    public static Optional<BalanceNotification> fromSummary(FinanceSummary summary) {
        Objects.requireNonNull(summary, "summary must not be null");
        BalanceStatus status = BalanceStatus.evaluate(summary.balance());
        if (status == BalanceStatus.POSITIVE) {
            return Optional.empty();
        }
        return Optional.of(new BalanceNotification(summary.balance(), status));
    }
}

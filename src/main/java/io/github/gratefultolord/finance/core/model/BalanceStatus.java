package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.Objects;

public enum BalanceStatus {
    POSITIVE,
    ZERO,
    NEGATIVE;

    public static BalanceStatus evaluate(BigDecimal balance) {
        Objects.requireNonNull(balance, "balance must not be null");
        return switch (balance.signum()) {
            case -1 -> NEGATIVE;
            case 0 -> ZERO;
            default -> POSITIVE;
        };
    }
}

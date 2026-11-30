package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.Objects;

import io.github.gratefultolord.finance.core.model.TransactionTotals;

public record FinanceSummary(BigDecimal totalIncome, BigDecimal totalExpenses, BigDecimal balance) {
    public FinanceSummary {
        Objects.requireNonNull(totalIncome, "totalIncome must not be null");
        Objects.requireNonNull(totalExpenses, "totalExpenses must not be null");
        Objects.requireNonNull(balance, "balance must not be null");

        if (totalIncome.signum() < 0) {
            throw new IllegalArgumentException("totalIncome must not be negative");
        }
        if (totalExpenses.signum() < 0) {
            throw new IllegalArgumentException("totalExpenses must not be negative");
        }
        if (totalIncome.subtract(totalExpenses).compareTo(balance) != 0) {
            throw new IllegalArgumentException("balance must equal totalIncome minus totalExpenses");
        }
    }

    public static FinanceSummary fromTotals(TransactionTotals totals) {
        Objects.requireNonNull(totals, "totals must not be null");
        return new FinanceSummary(totals.totalIncome(), totals.totalExpenses(), totals.balance());
    }
}

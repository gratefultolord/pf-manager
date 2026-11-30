package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.Objects;

public record TransactionTotals(BigDecimal totalIncome, BigDecimal totalExpenses) {
    public TransactionTotals {
        Objects.requireNonNull(totalIncome, "totalIncome must not be null");
        Objects.requireNonNull(totalExpenses, "totalExpenses must not be null");
        if (totalIncome.signum() < 0) {
            throw new IllegalArgumentException("totalIncome must not be negative");
        }
        if (totalExpenses.signum() < 0) {
            throw new IllegalArgumentException("totalExpenses must not be negative");
        }
    }

    public BigDecimal balance() {
        return totalIncome.subtract(totalExpenses);
    }

    public static TransactionTotals fromTransactions(Iterable<Transaction> transactions) {
        Objects.requireNonNull(transactions, "transactions must not be null");
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpenses = BigDecimal.ZERO;

        for (Transaction transaction : transactions) {
            Objects.requireNonNull(transaction, "transaction must not be null");
            switch (transaction.getType()) {
                case INCOME -> totalIncome = totalIncome.add(transaction.getAmount());
                case EXPENSE -> totalExpenses = totalExpenses.add(transaction.getAmount());
            }
        }

        return new TransactionTotals(totalIncome, totalExpenses);
    }
}

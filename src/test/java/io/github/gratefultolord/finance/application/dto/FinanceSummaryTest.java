package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.TransactionTotals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FinanceSummaryTest {
    @Test
    void shouldCreateConsistentSummary() {
        BigDecimal income = new BigDecimal("63000");
        BigDecimal expenses = new BigDecimal("8300");
        BigDecimal balance = new BigDecimal("54700");

        FinanceSummary summary = new FinanceSummary(income, expenses, balance);

        assertEquals(income, summary.totalIncome());
        assertEquals(expenses, summary.totalExpenses());
        assertEquals(balance, summary.balance());
    }

    @Test
    void shouldAcceptZeroIncomeAndExpenses() {
        FinanceSummary summary = new FinanceSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        assertEquals(0, summary.totalIncome().signum());
        assertEquals(0, summary.totalExpenses().signum());
        assertEquals(0, summary.balance().signum());
    }

    @Test
    void shouldAcceptNegativeBalance() {
        BigDecimal balance = new BigDecimal("-9");

        FinanceSummary summary = new FinanceSummary(BigDecimal.ONE, BigDecimal.TEN, balance);

        assertEquals(balance, summary.balance());
    }

    @Test
    void shouldRejectNullComponents() {
        assertThrows(NullPointerException.class, () -> new FinanceSummary(null, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(NullPointerException.class, () -> new FinanceSummary(BigDecimal.ZERO, null, BigDecimal.ZERO));
        assertThrows(NullPointerException.class, () -> new FinanceSummary(BigDecimal.ZERO, BigDecimal.ZERO, null));
    }

    @Test
    void shouldRejectNegativeIncomeEvenWhenBalanceIsConsistent() {
        BigDecimal negativeIncome = BigDecimal.ONE.negate();

        assertThrows(IllegalArgumentException.class,
                () -> new FinanceSummary(negativeIncome, BigDecimal.ZERO, negativeIncome));
    }

    @Test
    void shouldRejectNegativeExpensesEvenWhenBalanceIsConsistent() {
        BigDecimal negativeExpenses = BigDecimal.ONE.negate();

        assertThrows(IllegalArgumentException.class,
                () -> new FinanceSummary(BigDecimal.ZERO, negativeExpenses, BigDecimal.ONE));
    }

    @Test
    void shouldRejectInconsistentBalance() {
        assertThrows(IllegalArgumentException.class,
                () -> new FinanceSummary(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.TEN));
    }

    @Test
    void shouldAcceptConsistentAmountsWithDifferentScales() {
        BigDecimal income = new BigDecimal("5000.00");
        BigDecimal expenses = new BigDecimal("800.0");
        BigDecimal balance = new BigDecimal("4200");

        FinanceSummary summary = new FinanceSummary(income, expenses, balance);

        assertEquals(0, balance.compareTo(summary.balance()));
    }

    @Test
    void shouldCreateSummaryFromTransactionTotals() {
        TransactionTotals totals = new TransactionTotals(new BigDecimal("5000.00"), new BigDecimal("800.0"));

        FinanceSummary summary = FinanceSummary.fromTotals(totals);

        assertEquals(new FinanceSummary(new BigDecimal("5000.00"), new BigDecimal("800.0"),
                new BigDecimal("4200.00")), summary);
    }

    @Test
    void shouldCreateSummaryFromZeroTotals() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.ZERO, BigDecimal.ZERO);

        assertEquals(new FinanceSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
                FinanceSummary.fromTotals(totals));
    }

    @Test
    void shouldCreateSummaryWithNegativeBalanceFromTotals() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.ONE, BigDecimal.TEN);

        assertEquals(new FinanceSummary(BigDecimal.ONE, BigDecimal.TEN, new BigDecimal("-9")),
                FinanceSummary.fromTotals(totals));
    }

    @Test
    void shouldRejectNullTransactionTotals() {
        assertThrows(NullPointerException.class, () -> FinanceSummary.fromTotals(null));
    }
}

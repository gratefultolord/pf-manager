package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionTotalsTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 1, 12, 0);

    @Test
    void shouldCreateValidTotals() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.TEN, BigDecimal.ONE);

        assertEquals(BigDecimal.TEN, totals.totalIncome());
        assertEquals(BigDecimal.ONE, totals.totalExpenses());
    }

    @Test
    void shouldRejectNullIncome() {
        assertThrows(NullPointerException.class, () -> new TransactionTotals(null, BigDecimal.ZERO));
    }

    @Test
    void shouldRejectNullExpenses() {
        assertThrows(NullPointerException.class, () -> new TransactionTotals(BigDecimal.ZERO, null));
    }

    @Test
    void shouldRejectNegativeIncome() {
        assertThrows(IllegalArgumentException.class, () -> new TransactionTotals(BigDecimal.ONE.negate(), BigDecimal.ZERO));
    }

    @Test
    void shouldRejectNegativeExpenses() {
        assertThrows(IllegalArgumentException.class, () -> new TransactionTotals(BigDecimal.ZERO, BigDecimal.ONE.negate()));
    }

    @Test
    void shouldAcceptZeroTotals() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.ZERO, BigDecimal.ZERO);

        assertTotals(totals, "0", "0", "0");
    }

    @Test
    void shouldCalculatePositiveBalance() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.TEN, BigDecimal.ONE);

        assertEquals(new BigDecimal("9"), totals.balance());
    }

    @Test
    void shouldCalculateNegativeBalance() {
        TransactionTotals totals = new TransactionTotals(BigDecimal.ONE, BigDecimal.TEN);

        assertEquals(new BigDecimal("-9"), totals.balance());
    }

    @Test
    void shouldCalculateZeroBalanceForEqualAmountsWithDifferentScales() {
        TransactionTotals totals = new TransactionTotals(new BigDecimal("10.00"), BigDecimal.TEN);

        assertEquals(0, totals.balance().signum());
    }

    @Test
    void shouldAggregateEmptyCollection() {
        assertTotals(TransactionTotals.fromTransactions(List.of()), "0", "0", "0");
    }

    @Test
    void shouldAggregateIncomeOnly() {
        List<Transaction> transactions = List.of(transaction(TransactionType.INCOME, "5000"),
                transaction(TransactionType.INCOME, "2000"));

        assertTotals(TransactionTotals.fromTransactions(transactions), "7000", "0", "7000");
    }

    @Test
    void shouldAggregateExpensesOnly() {
        List<Transaction> transactions = List.of(transaction(TransactionType.EXPENSE, "800"),
                transaction(TransactionType.EXPENSE, "200"));

        assertTotals(TransactionTotals.fromTransactions(transactions), "0", "1000", "-1000");
    }

    @Test
    void shouldAggregateMixedTransactionsWithoutChangingCollection() {
        Transaction salary = transaction(TransactionType.INCOME, "60000");
        Transaction food = transaction(TransactionType.EXPENSE, "800");
        Transaction bonus = transaction(TransactionType.INCOME, "3000");
        Transaction transport = transaction(TransactionType.EXPENSE, "7500");
        List<Transaction> transactions = new ArrayList<>(List.of(salary, food, bonus, transport));

        TransactionTotals totals = TransactionTotals.fromTransactions(transactions);

        assertTotals(totals, "63000", "8300", "54700");
        assertEquals(List.of(salary, food, bonus, transport), transactions);
    }

    @Test
    void shouldAggregateFractionalAmountsWithoutRounding() {
        List<Transaction> transactions = List.of(transaction(TransactionType.INCOME, "100.1"),
                transaction(TransactionType.INCOME, "0.2"), transaction(TransactionType.EXPENSE, "0.0001"),
                transaction(TransactionType.EXPENSE, "3.005"));

        assertTotals(TransactionTotals.fromTransactions(transactions), "100.3", "3.0051", "97.2949");
    }

    @Test
    void shouldPreserveConstructorComponentScales() {
        BigDecimal income = new BigDecimal("10.0000");
        BigDecimal expenses = new BigDecimal("0.01000");

        TransactionTotals totals = new TransactionTotals(income, expenses);

        assertEquals(income, totals.totalIncome());
        assertEquals(expenses, totals.totalExpenses());
    }

    @Test
    void shouldRejectNullIterable() {
        assertThrows(NullPointerException.class, () -> TransactionTotals.fromTransactions(null));
    }

    @Test
    void shouldRejectNullTransactionInIterable() {
        List<Transaction> transactions = new ArrayList<>();
        transactions.add(transaction(TransactionType.INCOME, "5000"));
        transactions.add(null);

        assertThrows(NullPointerException.class, () -> TransactionTotals.fromTransactions(transactions));
    }

    @Test
    void shouldSupportDifferentIterableImplementations() {
        List<Transaction> list = List.of(transaction(TransactionType.INCOME, "5000"),
                transaction(TransactionType.EXPENSE, "800"));
        Iterable<Transaction> set = new LinkedHashSet<>(list);
        Iterable<Transaction> iteratorSource = list::iterator;

        assertTotals(TransactionTotals.fromTransactions(list), "5000", "800", "4200");
        assertTotals(TransactionTotals.fromTransactions(set), "5000", "800", "4200");
        assertTotals(TransactionTotals.fromTransactions(iteratorSource), "5000", "800", "4200");
    }

    @Test
    void shouldKeepTotalsIndependentOfLaterCollectionChanges() {
        List<Transaction> transactions = new ArrayList<>(List.of(transaction(TransactionType.INCOME, "5000")));
        TransactionTotals before = TransactionTotals.fromTransactions(transactions);

        transactions.add(transaction(TransactionType.EXPENSE, "800"));

        assertTotals(before, "5000", "0", "5000");
        assertTotals(TransactionTotals.fromTransactions(transactions), "5000", "800", "4200");
    }

    @Test
    void shouldRequestIteratorOnlyOnce() {
        List<Transaction> transactions = List.of(transaction(TransactionType.INCOME, "5000"),
                transaction(TransactionType.EXPENSE, "800"), transaction(TransactionType.INCOME, "200"));
        AtomicInteger iteratorCalls = new AtomicInteger();
        Iterable<Transaction> singlePass = () -> {
            if (iteratorCalls.incrementAndGet() > 1) {
                throw new IllegalStateException("Iterable traversed more than once");
            }
            return transactions.iterator();
        };

        TransactionTotals totals = TransactionTotals.fromTransactions(singlePass);

        assertEquals(1, iteratorCalls.get());
        assertTotals(totals, "5200", "800", "4400");
    }

    private static Transaction transaction(TransactionType type, String amount) {
        return new Transaction(UUID.randomUUID(), new BigDecimal(amount), type, CATEGORY_ID, CREATED_AT);
    }

    private static void assertTotals(TransactionTotals totals, String income, String expenses, String balance) {
        assertEquals(0, new BigDecimal(income).compareTo(totals.totalIncome()));
        assertEquals(0, new BigDecimal(expenses).compareTo(totals.totalExpenses()));
        assertEquals(0, new BigDecimal(balance).compareTo(totals.balance()));
    }
}

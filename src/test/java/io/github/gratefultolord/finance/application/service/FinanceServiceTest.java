package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinanceServiceTest {
    private static final String PASSWORD_HASH = "example-hash";
    private static final String SALARY = "Зарплата";
    private static final String FOOD = "Еда";

    private final UserSession session = new UserSession();
    private final FinanceService financeService = new FinanceService(session);

    @Test
    void shouldRejectNullSession() {
        assertThrows(NullPointerException.class, () -> new FinanceService(null));
    }

    @Test
    void shouldAddIncomeWithCategoryIdAndCorrectType() {
        Wallet wallet = startSession();
        Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);

        Transaction transaction = financeService.addIncome(new BigDecimal("60000"), SALARY);

        assertEquals(TransactionType.INCOME, transaction.getType());
        assertEquals(salary.getId(), transaction.getCategoryId());
        assertAmount("60000", transaction.getAmount());
        assertEquals(List.of(transaction), wallet.getTransactions());
        assertAmount("60000", wallet.getBalance());
    }

    @Test
    void shouldAddExpenseWithCategoryIdAndCorrectType() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);

        Transaction transaction = financeService.addExpense(new BigDecimal("800"), FOOD);

        assertEquals(TransactionType.EXPENSE, transaction.getType());
        assertEquals(food.getId(), transaction.getCategoryId());
        assertAmount("800", transaction.getAmount());
        assertEquals(List.of(transaction), wallet.getTransactions());
        assertAmount("-800", wallet.getBalance());
    }

    @ParameterizedTest
    @ValueSource(strings = {"еДА", " \tЕда  ", "  ЕДА  "})
    void shouldFindCategoryIgnoringCaseAndSurroundingWhitespace(String categoryName) {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);

        Transaction transaction = financeService.addExpense(BigDecimal.ONE, categoryName);

        assertEquals(food.getId(), transaction.getCategoryId());
        assertEquals(List.of(transaction), wallet.getTransactions());
    }

    @Test
    void shouldKeepMultipleTransactionsAndUpdateBalanceAfterEachOperation() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction income = financeService.addIncome(new BigDecimal("60000"), SALARY);
        BigDecimal balanceAfterIncome = wallet.getBalance();

        Transaction expense = financeService.addExpense(new BigDecimal("800"), FOOD);

        assertEquals(List.of(income, expense), wallet.getTransactions());
        assertAmount("60000", balanceAfterIncome);
        assertAmount("59200", wallet.getBalance());
    }

    @Test
    void shouldRejectIncomeWithoutActiveSessionBeforeValidatingArguments() {
        assertThrows(IllegalStateException.class, () -> financeService.addIncome(BigDecimal.ONE, SALARY));
        assertThrows(IllegalStateException.class, () -> financeService.addIncome(null, null));
    }

    @Test
    void shouldRejectExpenseWithoutActiveSessionBeforeValidatingArguments() {
        assertThrows(IllegalStateException.class, () -> financeService.addExpense(BigDecimal.ONE, FOOD));
        assertThrows(IllegalStateException.class, () -> financeService.addExpense(BigDecimal.ZERO, ""));
    }

    @Test
    void shouldRejectUnknownCategoryWithoutCreatingIt() {
        Wallet wallet = startSession();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> financeService.addExpense(BigDecimal.ONE, FOOD));

        assertEquals("Category not found: " + FOOD, exception.getMessage());
        assertTrue(wallet.getCategories().isEmpty());
        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldRejectIncomeInExpenseCategory() {
        Wallet wallet = startSession();
        wallet.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> financeService.addIncome(BigDecimal.ONE, FOOD));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldRejectExpenseInIncomeCategory() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);

        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(BigDecimal.ONE, SALARY));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldRejectNullAmount() {
        Wallet wallet = startSession();
        wallet.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(NullPointerException.class, () -> financeService.addExpense(null, FOOD));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.01"})
    void shouldRejectNonPositiveAmount(String value) {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        BigDecimal amount = new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> financeService.addIncome(amount, SALARY));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldRejectNullCategoryName() {
        Wallet wallet = startSession();

        assertThrows(NullPointerException.class, () -> financeService.addExpense(BigDecimal.ONE, null));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t "})
    void shouldRejectBlankCategoryName(String categoryName) {
        Wallet wallet = startSession();

        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(BigDecimal.ONE, categoryName));

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldPreserveWalletStateAfterRejectedOperation() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        wallet.setBudget(food.getId(), BigDecimal.TEN);
        Transaction expense = financeService.addExpense(BigDecimal.ONE, FOOD);

        assertThrows(IllegalArgumentException.class, () -> financeService.addIncome(BigDecimal.TEN, FOOD));

        assertEquals(List.of(expense), wallet.getTransactions());
        assertEquals(food.getId(), wallet.findCategoryByName(FOOD).orElseThrow().getId());
        assertAmount("9", wallet.getRemainingBudget(food.getId()));
        assertAmount("-1", wallet.getBalance());
    }

    @Test
    void shouldAllowExpenseAboveBudgetAndAvailableBalance() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        wallet.setBudget(food.getId(), new BigDecimal("400"));
        Transaction income = financeService.addIncome(new BigDecimal("500"), SALARY);

        Transaction expense = financeService.addExpense(new BigDecimal("800"), FOOD);

        assertEquals(List.of(income, expense), wallet.getTransactions());
        assertAmount("-400", wallet.getRemainingBudget(food.getId()));
        assertAmount("-300", wallet.getBalance());
    }

    @Test
    void shouldKeepFractionalAmountsPrecise() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);

        financeService.addIncome(new BigDecimal("0.1"), SALARY);
        financeService.addIncome(new BigDecimal("0.2"), SALARY);
        Transaction expense = financeService.addExpense(new BigDecimal("0.0001"), FOOD);

        assertAmount("0.0001", expense.getAmount());
        assertAmount("0.3", wallet.getTotalIncome());
        assertAmount("0.2999", wallet.getBalance());
    }

    @Test
    void shouldUseOnlyCurrentUsersWalletWhenSwitchingAccounts() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        Wallet alicesWallet = alice.getWallet();
        Wallet bobsWallet = bob.getWallet();
        Category alicesFood = alicesWallet.createCategory(FOOD, TransactionType.EXPENSE);
        Category bobsFood = bobsWallet.createCategory(FOOD, TransactionType.EXPENSE);

        session.start(alice);
        Transaction alicesExpense = financeService.addExpense(BigDecimal.ONE, FOOD);
        assertTrue(bobsWallet.getTransactions().isEmpty());
        session.clear();
        session.start(bob);
        Transaction bobsExpense = financeService.addExpense(BigDecimal.TEN, FOOD);

        assertEquals(alicesFood.getId(), alicesExpense.getCategoryId());
        assertEquals(bobsFood.getId(), bobsExpense.getCategoryId());
        assertEquals(List.of(alicesExpense), alicesWallet.getTransactions());
        assertEquals(List.of(bobsExpense), bobsWallet.getTransactions());
        assertAmount("-1", alicesWallet.getBalance());
        assertAmount("-10", bobsWallet.getBalance());
    }

    @Test
    void shouldRejectOperationsAfterSessionEnds() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction income = financeService.addIncome(BigDecimal.TEN, SALARY);
        session.clear();

        assertThrows(IllegalStateException.class, () -> financeService.addIncome(BigDecimal.ONE, SALARY));
        assertThrows(IllegalStateException.class, () -> financeService.addExpense(BigDecimal.ONE, FOOD));

        assertEquals(List.of(income), wallet.getTransactions());
        assertAmount("10", wallet.getBalance());
    }

    @Test
    void shouldReturnZeroSummaryForEmptyWallet() {
        startSession();

        FinanceSummary summary = financeService.getSummary();

        assertSummary(summary, "0", "0", "0");
        assertNotSame(summary, financeService.getSummary());
    }

    @Test
    void shouldReturnSummaryForWalletWithOnlyIncome() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        financeService.addIncome(new BigDecimal("5000"), SALARY);

        assertSummary(financeService.getSummary(), "5000", "0", "5000");
    }

    @Test
    void shouldReturnSummaryForWalletWithOnlyExpenses() {
        Wallet wallet = startSession();
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        financeService.addExpense(new BigDecimal("800"), FOOD);

        assertSummary(financeService.getSummary(), "0", "800", "-800");
    }

    @Test
    void shouldReturnSummaryWithIncomeAndExpenses() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        financeService.addIncome(new BigDecimal("60000"), SALARY);
        financeService.addExpense(new BigDecimal("800"), FOOD);

        assertSummary(financeService.getSummary(), "60000", "800", "59200");
    }

    @Test
    void shouldReturnNegativeBalanceWhenExpensesExceedIncome() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        financeService.addIncome(new BigDecimal("500.50"), SALARY);
        financeService.addExpense(new BigDecimal("800.25"), FOOD);

        assertSummary(financeService.getSummary(), "500.50", "800.25", "-299.75");
    }

    @Test
    void shouldReflectNewTransactionsWithoutChangingEarlierSummary() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        FinanceSummary before = financeService.getSummary();

        financeService.addExpense(new BigDecimal("800"), FOOD);
        FinanceSummary after = financeService.getSummary();

        assertSummary(before, "5000", "0", "5000");
        assertSummary(after, "5000", "800", "4200");
    }

    @Test
    void shouldRejectSummaryWithoutActiveSession() {
        assertThrows(IllegalStateException.class, financeService::getSummary);
    }

    @Test
    void shouldReturnIndependentSummariesWhenSwitchingUsers() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        alice.getWallet().createCategory(SALARY, TransactionType.INCOME);
        bob.getWallet().createCategory(FOOD, TransactionType.EXPENSE);
        session.start(alice);
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        FinanceSummary alicesSummary = financeService.getSummary();

        session.clear();
        session.start(bob);
        assertSummary(financeService.getSummary(), "0", "0", "0");
        financeService.addExpense(new BigDecimal("800"), FOOD);
        FinanceSummary bobsSummary = financeService.getSummary();
        session.clear();
        session.start(alice);

        assertSummary(bobsSummary, "0", "800", "-800");
        assertSummary(alicesSummary, "5000", "0", "5000");
        assertSummary(financeService.getSummary(), "5000", "0", "5000");
    }

    @Test
    void shouldRejectSummaryAfterSessionEnds() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        assertSummary(financeService.getSummary(), "5000", "0", "5000");

        session.clear();

        assertThrows(IllegalStateException.class, financeService::getSummary);
    }

    @Test
    void shouldReturnEmptyTransactionHistory() {
        startSession();

        assertEquals(List.of(), financeService.getTransactions());
    }

    @Test
    void shouldReturnTransactionsInInsertionOrder() {
        Wallet wallet = startSession();
        Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        LocalDateTime date = LocalDateTime.of(2026, 11, 30, 12, 0);
        Transaction first = new Transaction(UUID.randomUUID(), BigDecimal.TEN,
                TransactionType.INCOME, salary.getId(), date);
        Transaction second = new Transaction(UUID.randomUUID(), BigDecimal.ONE,
                TransactionType.EXPENSE, food.getId(), date.minusDays(1));
        Transaction third = new Transaction(UUID.randomUUID(), BigDecimal.TWO,
                TransactionType.INCOME, salary.getId(), date.plusDays(1));
        wallet.addTransaction(first);
        wallet.addTransaction(second);
        wallet.addTransaction(third);

        assertEquals(List.of(first, second, third), financeService.getTransactions());
    }

    @Test
    void shouldReturnUnmodifiableTransactionHistory() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction existing = financeService.addExpense(BigDecimal.ONE, FOOD);
        Transaction another = Transaction.create(BigDecimal.TEN, TransactionType.EXPENSE, food.getId());
        List<Transaction> history = financeService.getTransactions();

        assertThrows(UnsupportedOperationException.class, () -> history.add(another));
        assertThrows(UnsupportedOperationException.class, () -> history.remove(existing));
        assertThrows(UnsupportedOperationException.class, history::clear);

        assertEquals(List.of(existing), history);
        assertEquals(List.of(existing), financeService.getTransactions());
    }

    @Test
    void shouldReturnTransactionHistorySnapshot() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction income = financeService.addIncome(BigDecimal.TEN, SALARY);
        List<Transaction> before = financeService.getTransactions();

        Transaction expense = financeService.addExpense(BigDecimal.ONE, FOOD);
        List<Transaction> after = financeService.getTransactions();

        assertEquals(List.of(income), before);
        assertEquals(List.of(income, expense), after);
    }

    @Test
    void shouldRejectHistoryWithoutActiveSession() {
        assertThrows(IllegalStateException.class, financeService::getTransactions);
    }

    @Test
    void shouldReturnIndependentHistoriesWhenSwitchingUsers() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        alice.getWallet().createCategory(FOOD, TransactionType.EXPENSE);
        bob.getWallet().createCategory(FOOD, TransactionType.EXPENSE);
        session.start(alice);
        Transaction alicesExpense = financeService.addExpense(BigDecimal.ONE, FOOD);
        List<Transaction> alicesHistory = financeService.getTransactions();

        session.clear();
        session.start(bob);
        assertEquals(List.of(), financeService.getTransactions());
        Transaction bobsExpense = financeService.addExpense(BigDecimal.TEN, FOOD);
        assertEquals(List.of(bobsExpense), financeService.getTransactions());
        session.clear();
        session.start(alice);

        assertEquals(List.of(alicesExpense), alicesHistory);
        assertEquals(List.of(alicesExpense), financeService.getTransactions());
    }

    @Test
    void shouldRejectHistoryAfterSessionEnds() {
        Wallet wallet = startSession();
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction expense = financeService.addExpense(BigDecimal.ONE, FOOD);
        assertEquals(List.of(expense), financeService.getTransactions());

        session.clear();

        assertThrows(IllegalStateException.class, financeService::getTransactions);
    }

    private Wallet startSession() {
        User user = User.create("alice", PASSWORD_HASH);
        session.start(user);
        return user.getWallet();
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "Expected amount " + expected + " but was " + actual);
    }

    private static void assertSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }
}

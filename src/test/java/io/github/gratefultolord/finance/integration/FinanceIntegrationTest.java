package io.github.gratefultolord.finance.integration;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinanceIntegrationTest {
    private static final String SALARY = "Зарплата";
    private static final String FOOD = "Еда";
    private static final String TRANSPORT = "Транспорт";

    private final UserRepository userRepository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
    private final AuthService authService = new AuthService(userRepository, passwordHasher);
    private final UserSession session = new UserSession();
    private final FinanceService financeService = new FinanceService(session);
    private final char[] password = "example-password".toCharArray();

    @AfterEach
    void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Test
    void shouldCompleteFinancialWorkflow() {
        registerAndLogin("alice");
        createDefaultCategories();
        Wallet wallet = session.requireCurrentUser().getWallet();
        UUID salaryId = wallet.findCategoryByName(SALARY).orElseThrow().getId();
        UUID foodId = wallet.findCategoryByName(FOOD).orElseThrow().getId();
        UUID transportId = wallet.findCategoryByName(TRANSPORT).orElseThrow().getId();

        Transaction salary = financeService.addIncome(new BigDecimal("60000"), SALARY);
        Transaction bonus = financeService.addIncome(new BigDecimal("3000"), SALARY);
        Transaction food = financeService.addExpense(new BigDecimal("800"), FOOD);
        Transaction transport = financeService.addExpense(new BigDecimal("7500"), TRANSPORT);

        assertSummary(financeService.getSummary(), "63000", "8300", "54700");
        assertEquals(List.of(salary, bonus, food, transport), financeService.getTransactions());
        assertTransaction(salary, "60000", TransactionType.INCOME, salaryId);
        assertTransaction(bonus, "3000", TransactionType.INCOME, salaryId);
        assertTransaction(food, "800", TransactionType.EXPENSE, foodId);
        assertTransaction(transport, "7500", TransactionType.EXPENSE, transportId);
    }

    @Test
    void shouldRetainFinancialStateAfterRelogin() {
        registerAndLogin("alice");
        createDefaultCategories();
        Transaction income = financeService.addIncome(new BigDecimal("5000"), SALARY);
        Transaction food = financeService.addExpense(new BigDecimal("800"), FOOD);
        FinanceSummary before = financeService.getSummary();
        List<Transaction> history = financeService.getTransactions();
        assertSummary(before, "5000", "800", "4200");
        assertEquals(List.of(income, food), history);

        session.clear();
        login("alice");

        assertFinancialState(before, history);
        Transaction transport = financeService.addExpense(new BigDecimal("200"), TRANSPORT);
        assertSummary(financeService.getSummary(), "5000", "1000", "4000");
        assertEquals(List.of(income, food, transport), financeService.getTransactions());
    }

    @Test
    void shouldIsolateFinancialDataBetweenAccounts() {
        registerAndLogin("alice");
        createDefaultCategories();
        Wallet alicesWallet = session.requireCurrentUser().getWallet();
        UUID alicesSalaryId = alicesWallet.findCategoryByName(SALARY).orElseThrow().getId();
        UUID alicesFoodId = alicesWallet.findCategoryByName(FOOD).orElseThrow().getId();
        Transaction alicesIncome = financeService.addIncome(new BigDecimal("5000"), SALARY);
        Transaction alicesExpense = financeService.addExpense(new BigDecimal("800"), FOOD);
        assertSummary(financeService.getSummary(), "5000", "800", "4200");

        session.clear();
        registerAndLogin("bob");
        assertSummary(financeService.getSummary(), "0", "0", "0");
        assertTrue(financeService.getTransactions().isEmpty());
        Wallet bobsWallet = session.requireCurrentUser().getWallet();
        assertTrue(bobsWallet.getCategories().isEmpty());
        createDefaultCategories();
        UUID bobsSalaryId = bobsWallet.findCategoryByName(SALARY).orElseThrow().getId();
        UUID bobsFoodId = bobsWallet.findCategoryByName(FOOD).orElseThrow().getId();
        Transaction bobsIncome = financeService.addIncome(new BigDecimal("10000"), SALARY);
        Transaction bobsExpense = financeService.addExpense(new BigDecimal("2000"), FOOD);

        assertNotEquals(alicesSalaryId, bobsSalaryId);
        assertNotEquals(alicesFoodId, bobsFoodId);
        assertEquals(bobsSalaryId, bobsIncome.getCategoryId());
        assertEquals(bobsFoodId, bobsExpense.getCategoryId());
        assertSummary(financeService.getSummary(), "10000", "2000", "8000");
        assertEquals(List.of(bobsIncome, bobsExpense), financeService.getTransactions());

        session.clear();
        login("alice");

        Wallet reopenedWallet = session.requireCurrentUser().getWallet();
        assertEquals(alicesSalaryId, reopenedWallet.findCategoryByName(SALARY).orElseThrow().getId());
        assertEquals(alicesFoodId, reopenedWallet.findCategoryByName(FOOD).orElseThrow().getId());
        assertTrue(reopenedWallet.findCategoryById(bobsFoodId).isEmpty());
        assertEquals(alicesSalaryId, alicesIncome.getCategoryId());
        assertEquals(alicesFoodId, alicesExpense.getCategoryId());
        assertSummary(financeService.getSummary(), "5000", "800", "4200");
        assertEquals(List.of(alicesIncome, alicesExpense), financeService.getTransactions());
    }

    @Test
    void shouldPreserveFinancialStateAfterRejectedTransaction() {
        registerAndLogin("alice");
        createDefaultCategories();
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        financeService.addExpense(new BigDecimal("800"), FOOD);
        FinanceSummary before = financeService.getSummary();
        List<Transaction> history = financeService.getTransactions();

        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(BigDecimal.ONE, SALARY));
        assertFinancialState(before, history);

        assertThrows(IllegalArgumentException.class, () -> financeService.addIncome(BigDecimal.ONE, "Премия"));
        assertFinancialState(before, history);
        assertTrue(session.requireCurrentUser().getWallet().findCategoryByName("Премия").isEmpty());

        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(new BigDecimal("-0.01"), FOOD));
        assertFinancialState(before, history);
    }

    @Test
    void shouldKeepSummaryConsistentWithTransactionHistory() {
        registerAndLogin("alice");
        createDefaultCategories();
        financeService.addIncome(new BigDecimal("100.1"), SALARY);
        financeService.addIncome(new BigDecimal("0.2"), SALARY);
        financeService.addExpense(new BigDecimal("0.0001"), FOOD);
        financeService.addExpense(new BigDecimal("3.005"), TRANSPORT);

        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expenses = BigDecimal.ZERO;
        for (Transaction transaction : financeService.getTransactions()) {
            switch (transaction.getType()) {
                case INCOME -> income = income.add(transaction.getAmount());
                case EXPENSE -> expenses = expenses.add(transaction.getAmount());
            }
        }

        FinanceSummary summary = financeService.getSummary();
        assertEquals(0, income.compareTo(summary.totalIncome()));
        assertEquals(0, expenses.compareTo(summary.totalExpenses()));
        assertEquals(0, income.subtract(expenses).compareTo(summary.balance()));
        assertSummary(summary, "100.3", "3.0051", "97.2949");
    }

    @Test
    void shouldRejectAllFinancialOperationsOutsideActiveSession() {
        authService.register("alice", password);
        assertFinancialOperationsRequireSession();

        login("alice");
        createDefaultCategories();
        Transaction income = financeService.addIncome(new BigDecimal("5000"), SALARY);
        Transaction expense = financeService.addExpense(new BigDecimal("800"), FOOD);
        assertSummary(financeService.getSummary(), "5000", "800", "4200");
        assertEquals(List.of(income, expense), financeService.getTransactions());

        session.clear();
        assertFinancialOperationsRequireSession();
    }

    private void registerAndLogin(String username) {
        authService.register(username, password);
        login(username);
    }

    private void login(String username) {
        session.start(authService.login(username, password));
    }

    private void createDefaultCategories() {
        Wallet wallet = session.requireCurrentUser().getWallet();
        wallet.createCategory(SALARY, TransactionType.INCOME);
        wallet.createCategory(FOOD, TransactionType.EXPENSE);
        wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
    }

    private void assertFinancialState(FinanceSummary summary, List<Transaction> history) {
        assertEquals(summary, financeService.getSummary());
        assertEquals(history, financeService.getTransactions());
    }

    private void assertFinancialOperationsRequireSession() {
        assertThrows(IllegalStateException.class, () -> financeService.addIncome(BigDecimal.ONE, SALARY));
        assertThrows(IllegalStateException.class, () -> financeService.addExpense(BigDecimal.ONE, FOOD));
        assertThrows(IllegalStateException.class, financeService::getSummary);
        assertThrows(IllegalStateException.class, financeService::getTransactions);
    }

    private static void assertTransaction(Transaction transaction, String amount, TransactionType type, UUID categoryId) {
        assertAmount(amount, transaction.getAmount());
        assertEquals(type, transaction.getType());
        assertEquals(categoryId, transaction.getCategoryId());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }

    private static void assertSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }
}

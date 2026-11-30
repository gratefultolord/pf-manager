package io.github.gratefultolord.finance.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.CategoryStatistics;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.StatisticsResult;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticsIntegrationTest {
    private static final String SALARY = "Зарплата";
    private static final String BONUS = "Премия";
    private static final String FOOD = "Еда";
    private static final String GROCERIES = "Продукты";
    private static final String TRANSPORT = "Транспорт";
    private static final String ENTERTAINMENT = "Развлечения";
    private static final String HEALTH = "Здоровье";
    private static final String TRAVEL = "Путешествия";
    private static final LocalDate NOVEMBER_START = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOVEMBER_END = LocalDate.of(2026, 11, 30);

    private final UserRepository userRepository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
    private final AuthService authService = new AuthService(userRepository, passwordHasher);
    private final UserSession session = new UserSession();
    private final FinanceService financeService = new FinanceService(session);
    private final CategoryService categoryService = new CategoryService(session);
    private final BudgetService budgetService = new BudgetService(session);
    private final StatisticsService statisticsService = new StatisticsService(session);
    private final char[] password = "example-password".toCharArray();

    @AfterEach
    void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Test
    void shouldCompleteStatisticsWorkflow() {
        registerAndLogin("alice");
        CategoryDto salary = categoryService.createCategory(SALARY, INCOME);
        CategoryDto bonus = categoryService.createCategory(BONUS, INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, EXPENSE);
        CategoryDto entertainment = categoryService.createCategory(ENTERTAINMENT, EXPENSE);

        Transaction salaryIncome = financeService.addIncome(new BigDecimal("60000"), SALARY);
        Transaction bonusIncome = financeService.addIncome(new BigDecimal("3000"), BONUS);
        Transaction firstMeal = financeService.addExpense(new BigDecimal("800"), FOOD);
        Transaction secondMeal = financeService.addExpense(new BigDecimal("1200"), FOOD);
        Transaction fare = financeService.addExpense(new BigDecimal("1500"), TRANSPORT);
        Transaction leisure = financeService.addExpense(new BigDecimal("3000"), ENTERTAINMENT);
        List<Transaction> history = List.of(salaryIncome, bonusIncome, firstMeal, secondMeal, fare, leisure);
        TransactionFilter filter = TransactionFilter.all();

        FinanceSummary summary = assertSelection(filter, history, List.of(group(food, "2000"), group(salary, "60000"),
                group(bonus, "3000"), group(entertainment, "3000"), group(transport, "1500")));
        assertSummary(summary, "63000", "6500", "56500");
        assertEquals(financeService.getSummary(), summary);
        assertEquals(history, financeService.getTransactions());
    }

    @Test
    void shouldCalculateStatisticsForHistoricalPeriod() {
        Wallet wallet = registerAndLogin("alice").getWallet();
        CategoryDto salary = categoryService.createCategory(SALARY, INCOME);
        CategoryDto bonus = categoryService.createCategory(BONUS, INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, EXPENSE);
        CategoryDto entertainment = categoryService.createCategory(ENTERTAINMENT, EXPENSE);

        Transaction octoberMeal = addHistoricalTransaction(wallet, food, "500", NOVEMBER_START.minusDays(1).atTime(12, 0));
        Transaction salaryIncome = addHistoricalTransaction(wallet, salary, "60000", NOVEMBER_START.atStartOfDay());
        Transaction firstMeal = addHistoricalTransaction(wallet, food, "800", NOVEMBER_START.plusDays(4).atTime(12, 0));
        Transaction fare = addHistoricalTransaction(wallet, transport, "1500", NOVEMBER_START.plusDays(9).atTime(12, 0));
        Transaction bonusIncome = addHistoricalTransaction(wallet, bonus, "3000", NOVEMBER_START.plusDays(14).atTime(12, 0));
        Transaction secondMeal = addHistoricalTransaction(wallet, food, "1200", NOVEMBER_START.plusDays(19).atTime(12, 0));
        Transaction leisure = addHistoricalTransaction(wallet, entertainment, "3000", NOVEMBER_END.atTime(LocalTime.MAX));
        Transaction decemberMeal = addHistoricalTransaction(wallet, food, "400", NOVEMBER_END.plusDays(1).atStartOfDay());

        TransactionFilter all = TransactionFilter.all();
        TransactionFilter november = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of());
        TransactionFilter novemberExpenses = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, EXPENSE, Set.of());
        TransactionFilter selectedExpenses = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, EXPENSE, Set.of(FOOD, TRANSPORT));

        FinanceSummary fullHistory = assertSelection(all,
                List.of(octoberMeal, salaryIncome, firstMeal, fare, bonusIncome, secondMeal, leisure,
                decemberMeal), List.of(group(food, "2900"), group(salary, "60000"), group(bonus, "3000"),
                group(entertainment, "3000"), group(transport, "1500")));
        assertSummary(fullHistory, "63000", "7400", "55600");

        FinanceSummary novemberSummary = assertSelection(november,
                List.of(salaryIncome, firstMeal, fare, bonusIncome, secondMeal, leisure),
                List.of(group(food, "2000"), group(salary, "60000"), group(bonus, "3000"),
                        group(entertainment, "3000"), group(transport, "1500")));
        assertSummary(novemberSummary, "63000", "6500", "56500");

        FinanceSummary expenseSummary = assertSelection(novemberExpenses, List.of(firstMeal, fare, secondMeal, leisure),
                List.of(group(food, "2000"), group(entertainment, "3000"), group(transport, "1500")));
        assertSummary(expenseSummary, "0", "6500", "-6500");

        FinanceSummary selectedSummary = assertSelection(selectedExpenses, List.of(firstMeal, fare, secondMeal),
                List.of(group(food, "2000"), group(transport, "1500")));
        assertSummary(selectedSummary, "0", "3500", "-3500");
    }

    @Test
    void shouldKeepStatisticsConsistentWithBudgetSummaries() {
        registerAndLogin("alice");
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, EXPENSE);
        CategoryDto entertainment = categoryService.createCategory(ENTERTAINMENT, EXPENSE);
        CategoryDto health = categoryService.createCategory(HEALTH, EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        budgetService.setBudget(TRANSPORT, new BigDecimal("2000"));
        budgetService.setBudget(ENTERTAINMENT, new BigDecimal("2500"));
        budgetService.setBudget(HEALTH, new BigDecimal("1000"));
        financeService.addExpense(new BigDecimal("800"), FOOD);
        financeService.addExpense(new BigDecimal("1200"), FOOD);
        financeService.addExpense(new BigDecimal("1500"), TRANSPORT);
        financeService.addExpense(new BigDecimal("3000"), ENTERTAINMENT);

        assertBudgetStatistics(
                List.of(group(food, "2000"), group(entertainment, "3000"), group(transport, "1500")),
                List.of(budget(food, "4000", "2000", "2000"), budget(health, "1000", "0", "1000"),
                        budget(entertainment, "2500", "3000", "-500"), budget(transport, "2000", "1500", "500")));

        financeService.addExpense(new BigDecimal("250"), FOOD);
        budgetService.setBudget(FOOD, new BigDecimal("5000"));

        assertBudgetStatistics(
                List.of(group(food, "2250"), group(entertainment, "3000"), group(transport, "1500")),
                List.of(budget(food, "5000", "2250", "2750"), budget(health, "1000", "0", "1000"),
                        budget(entertainment, "2500", "3000", "-500"), budget(transport, "2000", "1500", "500")));
    }

    @Test
    void shouldResolveWarningsAfterMissingCategoryIsCreated() {
        registerAndLogin("alice");
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, EXPENSE);
        Transaction meal = financeService.addExpense(new BigDecimal("2000"), FOOD);
        Transaction fare = financeService.addExpense(new BigDecimal("1500"), TRANSPORT);
        TransactionFilter filter = expenseFilter(FOOD, TRANSPORT, TRAVEL);

        StatisticsResult<List<Transaction>> historyBefore = statisticsService.getTransactionsWithWarnings(filter);
        StatisticsResult<FinanceSummary> summaryBefore = statisticsService.getSummaryWithWarnings(filter);
        StatisticsResult<List<CategoryStatistics>> groupsBefore = statisticsService.getCategoryStatisticsWithWarnings(filter);
        assertWarnings(historyBefore, TRAVEL);
        assertWarnings(summaryBefore, TRAVEL);
        assertWarnings(groupsBefore, TRAVEL);

        CategoryDto travel = categoryService.createCategory(TRAVEL, EXPENSE);
        Transaction trip = financeService.addExpense(new BigDecimal("500"), TRAVEL);

        FinanceSummary summaryAfter = assertSelection(filter, List.of(meal, fare, trip),
                List.of(group(food, "2000"), group(travel, "500"), group(transport, "1500")));
        assertSummary(summaryAfter, "0", "4000", "-4000");
        assertEquals(List.of(meal, fare), historyBefore.data());
        assertSummary(summaryBefore.data(), "0", "3500", "-3500");
        assertEquals(List.of(group(food, "2000"), group(transport, "1500")), groupsBefore.data());
        assertWarnings(historyBefore, TRAVEL);
        assertWarnings(summaryBefore, TRAVEL);
        assertWarnings(groupsBefore, TRAVEL);
    }

    @Test
    void shouldKeepStatisticsAndBudgetsConsistentAfterCategoryRename() {
        registerAndLogin("alice");
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        List<Transaction> history = List.of(financeService.addExpense(new BigDecimal("800"), FOOD),
                financeService.addExpense(new BigDecimal("1200"), FOOD));
        TransactionFilter all = TransactionFilter.all();
        TransactionFilter oldName = expenseFilter(FOOD);
        TransactionFilter newName = expenseFilter(GROCERIES);
        FinanceSummary fullSummary = statisticsService.getSummary(all);

        assertSummary(fullSummary, "0", "2000", "-2000");
        assertEquals(fullSummary, assertSelection(oldName, history, List.of(group(food, "2000"))));
        assertSummary(assertSelection(newName, List.of(), List.of(), GROCERIES), "0", "0", "0");
        assertEquals(budget(food, "4000", "2000", "2000"), budgetService.findBudgetSummary(FOOD).orElseThrow());

        CategoryDto renamed = categoryService.renameCategory(FOOD, GROCERIES);

        assertEquals(new CategoryDto(food.id(), GROCERIES, EXPENSE), renamed);
        assertSummary(assertSelection(oldName, List.of(), List.of(), FOOD), "0", "0", "0");
        assertEquals(fullSummary, assertSelection(newName, history, List.of(group(renamed, "2000"))));
        assertThrows(IllegalArgumentException.class, () -> budgetService.findBudgetSummary(FOOD));
        assertEquals(budget(renamed, "4000", "2000", "2000"),
                budgetService.findBudgetSummary(GROCERIES).orElseThrow());
        assertEquals(fullSummary, statisticsService.getSummary(all));
        assertEquals(fullSummary, financeService.getSummary());
        assertEquals(history, statisticsService.getTransactions(all));
        assertEquals(history, financeService.getTransactions());
    }

    @Test
    void shouldRetainStatisticsAfterRelogin() {
        registerAndLogin("alice");
        CategoryDto salary = categoryService.createCategory(SALARY, INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        budgetService.setBudget(TRANSPORT, new BigDecimal("2000"));
        Transaction income = financeService.addIncome(new BigDecimal("5000"), SALARY);
        Transaction meal = financeService.addExpense(new BigDecimal("800"), FOOD);
        Transaction fare = financeService.addExpense(new BigDecimal("500"), TRANSPORT);
        TransactionFilter filter = TransactionFilter.all();
        FinanceSummary summary = statisticsService.getSummary(filter);
        List<CategoryStatistics> groups = statisticsService.getCategoryStatistics(filter);
        List<Transaction> history = statisticsService.getTransactions(filter);
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();

        session.clear();
        login("alice");

        assertEquals(summary, statisticsService.getSummary(filter));
        assertEquals(groups, statisticsService.getCategoryStatistics(filter));
        assertEquals(history, statisticsService.getTransactions(filter));
        assertEquals(budgets, budgetService.getBudgetSummaries());

        Transaction extraMeal = financeService.addExpense(new BigDecimal("200"), FOOD);

        FinanceSummary updated = assertSelection(filter, List.of(income, meal, fare, extraMeal),
                List.of(group(food, "1000"), group(salary, "5000"), group(transport, "500")));
        assertSummary(updated, "5000", "1500", "3500");
        assertEquals(List.of(budget(food, "4000", "1000", "3000"), budget(transport, "2000", "500", "1500")),
                budgetService.getBudgetSummaries());
    }

    @Test
    void shouldIsolateStatisticsAndWarningsBetweenAccounts() {
        TransactionFilter filter = expenseFilter(FOOD, TRANSPORT, TRAVEL);
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto aliceFood = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto aliceTransport = categoryService.createCategory(TRANSPORT, EXPENSE);
        financeService.addIncome(new BigDecimal("60000"), SALARY);
        Transaction aliceMeal = financeService.addExpense(new BigDecimal("2000"), FOOD);
        Transaction aliceFare = financeService.addExpense(new BigDecimal("1500"), TRANSPORT);
        List<Transaction> aliceHistory = List.of(aliceMeal, aliceFare);
        List<CategoryStatistics> aliceGroups = List.of(group(aliceFood, "2000"), group(aliceTransport, "1500"));

        assertSummary(assertSelection(filter, aliceHistory, aliceGroups, TRAVEL), "0", "3500", "-3500");
        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "60000", "3500", "56500");

        session.clear();
        registerAndLogin("bob");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto bobFood = categoryService.createCategory(FOOD, EXPENSE);
        CategoryDto bobTravel = categoryService.createCategory(TRAVEL, EXPENSE);
        financeService.addIncome(new BigDecimal("80000"), SALARY);
        Transaction bobMeal = financeService.addExpense(new BigDecimal("5000"), FOOD);
        Transaction bobTrip = financeService.addExpense(new BigDecimal("3000"), TRAVEL);

        FinanceSummary bobSummary = assertSelection(filter, List.of(bobMeal, bobTrip),
                List.of(group(bobFood, "5000"), group(bobTravel, "3000")), TRANSPORT);
        assertSummary(bobSummary, "0", "8000", "-8000");
        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "80000", "8000", "72000");

        session.clear();
        login("alice");

        assertSummary(assertSelection(filter, aliceHistory, aliceGroups, TRAVEL), "0", "3500", "-3500");
        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "60000", "3500", "56500");
    }

    @Test
    void shouldRejectAllStatisticsQueriesOutsideActiveSession() {
        authService.register("alice", password);
        TransactionFilter filter = TransactionFilter.all();
        assertStatisticsQueriesRequireSession(filter);

        login("alice");
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);
        Transaction meal = financeService.addExpense(new BigDecimal("800"), FOOD);
        List<CategoryStatistics> groups = List.of(group(food, "800"));
        FinanceSummary summary = assertSelection(filter, List.of(meal), groups);
        assertSummary(summary, "0", "800", "-800");
        assertEquals(List.of(meal), statisticsService.getTransactions(filter));
        assertEquals(groups, statisticsService.getCategoryStatistics(filter));
        assertEquals(summary, statisticsService.getSummary(filter));

        session.clear();
        assertStatisticsQueriesRequireSession(filter);
    }

    private User registerAndLogin(String username) {
        authService.register(username, password);
        login(username);
        return session.requireCurrentUser();
    }

    private void login(String username) {
        session.start(authService.login(username, password));
    }

    private FinanceSummary assertSelection(TransactionFilter filter, List<Transaction> history,
                                           List<CategoryStatistics> groups, String... missingNames) {
        StatisticsResult<List<Transaction>> historyResult = statisticsService.getTransactionsWithWarnings(filter);
        StatisticsResult<List<CategoryStatistics>> groupResult = statisticsService.getCategoryStatisticsWithWarnings(filter);
        StatisticsResult<FinanceSummary> summaryResult = statisticsService.getSummaryWithWarnings(filter);

        assertEquals(history, historyResult.data());
        assertEquals(groups, groupResult.data());
        assertWarnings(historyResult, missingNames);
        assertWarnings(groupResult, missingNames);
        assertWarnings(summaryResult, missingNames);
        return summaryResult.data();
    }

    private void assertBudgetStatistics(List<CategoryStatistics> expectedGroups, List<BudgetSummary> expectedBudgets) {
        List<CategoryStatistics> groups = statisticsService.getCategoryStatistics(TransactionFilter.all());
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        assertEquals(expectedGroups, groups);
        assertEquals(expectedBudgets, budgets);

        for (CategoryStatistics group : groups) {
            BudgetSummary summary = budgetService.findBudgetSummary(group.categoryName()).orElseThrow();
            assertEquals(group.categoryId(), summary.categoryId());
            assertEquals(0, group.totalAmount().compareTo(summary.spent()));
            assertTrue(budgets.contains(summary));
        }
    }

    private void assertStatisticsQueriesRequireSession(TransactionFilter filter) {
        assertThrows(IllegalStateException.class, () -> statisticsService.getTransactions(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummary(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatistics(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getTransactionsWithWarnings(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummaryWithWarnings(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatisticsWithWarnings(filter));
    }

    private static Transaction addHistoricalTransaction(Wallet wallet, CategoryDto category, String amount,
                                                        LocalDateTime createdAt) {
        Transaction transaction = new Transaction(UUID.randomUUID(), new BigDecimal(amount), category.type(),
                category.id(), createdAt);
        wallet.addTransaction(transaction);
        return transaction;
    }

    private static TransactionFilter expenseFilter(String... names) {
        return new TransactionFilter(null, null, EXPENSE, Set.of(names));
    }

    private static CategoryStatistics group(CategoryDto category, String amount) {
        return new CategoryStatistics(category.id(), category.name(), category.type(), new BigDecimal(amount));
    }

    private static BudgetSummary budget(CategoryDto category, String limit, String spent, String remaining) {
        return new BudgetSummary(category.id(), category.name(), new BigDecimal(limit), new BigDecimal(spent),
                new BigDecimal(remaining));
    }

    private static void assertSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }

    private static void assertWarnings(StatisticsResult<?> result, String... missingNames) {
        assertEquals(Set.of(missingNames), result.missingCategoryNames());
        assertEquals(missingNames.length > 0, result.hasMissingCategories());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }
}

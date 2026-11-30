package io.github.gratefultolord.finance.integration;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.CategoryStatistics;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;
import io.github.gratefultolord.finance.application.dto.StatisticsResult;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.BudgetStatus;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.BalanceStatus.NEGATIVE;
import static io.github.gratefultolord.finance.core.model.BalanceStatus.ZERO;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.APPROACHING_LIMIT;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.LIMIT_EXCEEDED;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.LIMIT_REACHED;
import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationIntegrationTest {
    private static final String SALARY = "Зарплата";
    private static final String FOOD = "Еда";
    private static final String GROCERIES = "Продукты";
    private static final String TRANSPORT = "Транспорт";
    private static final String ZERO_AMOUNT = "0";
    private static final BalanceNotification ZERO_BALANCE = new BalanceNotification(BigDecimal.ZERO, ZERO);

    private final UserRepository userRepository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
    private final AuthService authService = new AuthService(userRepository, passwordHasher);
    private final UserSession session = new UserSession();
    private final FinanceService financeService = new FinanceService(session);
    private final CategoryService categoryService = new CategoryService(session);
    private final BudgetService budgetService = new BudgetService(session);
    private final StatisticsService statisticsService = new StatisticsService(session);
    private final NotificationService notificationService = new NotificationService(budgetService, financeService);
    private final char[] password = "example-password".toCharArray();

    @AfterEach
    void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Test
    void shouldCompleteFinancialNotificationWorkflow() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto transport = createBudget(TRANSPORT, "1500");
        CategoryDto entertainment = createBudget("Развлечения", "1000");
        CategoryDto health = createBudget("Здоровье", "2000");
        CategoryDto food = createBudget(FOOD, "4000");
        CategoryDto communications = categoryService.createCategory("Связь", EXPENSE);

        addIncome("5000");
        addExpense(food, "3200");
        addExpense(health, "200");
        addExpense(entertainment, "1500");
        addExpense(transport, "1500");
        addExpense(communications, "100");

        assertSummary(financeService.getSummary(), "5000", "6500", "-1500");
        BudgetNotification foodAlert = budgetAlert(food, "4000", "3200", APPROACHING_LIMIT);
        BudgetNotification entertainmentAlert = budgetAlert(entertainment, "1000", "1500", LIMIT_EXCEEDED);
        BudgetNotification transportAlert = budgetAlert(transport, "1500", "1500", LIMIT_REACHED);
        BalanceNotification balanceAlert = new BalanceNotification(new BigDecimal("-1500"), NEGATIVE);

        List<FinancialNotification> combined = notificationService.getNotifications();
        assertEquals(List.of(foodAlert, entertainmentAlert, transportAlert, balanceAlert), combined);
        assertEquals(combined.subList(0, 3), notificationService.getBudgetNotifications());
        assertEquals(Optional.of(combined.getLast()), notificationService.getBalanceNotification());
    }

    @Test
    void shouldTrackBudgetNotificationLifecycle() {
        registerAndLogin("alice");
        CategoryDto food = createBudget(FOOD, "4000");

        addExpense(food, "3199.99");
        assertBudgetSummary(food, "4000", "3199.99", "800.01");
        assertTrue(notificationService.getBudgetNotifications().isEmpty());

        addExpense(food, "0.01");
        assertBudgetState(food, "4000", "3200.00", "800.00", APPROACHING_LIMIT);

        addExpense(food, "800");
        assertBudgetState(food, "4000", "4000.00", "0.00", LIMIT_REACHED);

        addExpense(food, "0.01");
        assertBudgetState(food, "4000", "4000.01", "-0.01", LIMIT_EXCEEDED);

        budgetService.setBudget(FOOD, new BigDecimal("6000"));
        assertBudgetSummary(food, "6000", "4000.01", "1999.99");
        assertTrue(notificationService.getBudgetNotifications().isEmpty());

        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        assertBudgetState(food, "4000", "4000.01", "-0.01", LIMIT_EXCEEDED);
    }

    @Test
    void shouldTrackBalanceNotificationLifecycle() {
        registerAndLogin("alice");
        assertBalanceState(ZERO_AMOUNT, ZERO_AMOUNT, ZERO_AMOUNT, Optional.of(ZERO_BALANCE));
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, EXPENSE);

        addIncome("1000");
        assertBalanceState("1000", ZERO_AMOUNT, "1000", Optional.empty());

        addExpense(food, "1000");
        assertBalanceState("1000", "1000", ZERO_AMOUNT, Optional.of(ZERO_BALANCE));

        addExpense(food, "500");
        assertBalanceState("1000", "1500", "-500",
                Optional.of(new BalanceNotification(new BigDecimal("-500"), NEGATIVE)));

        addIncome("500");
        assertBalanceState("1500", "1500", ZERO_AMOUNT, Optional.of(ZERO_BALANCE));

        addIncome("100");
        assertBalanceState("1600", "1500", "100", Optional.empty());
    }

    @Test
    void shouldKeepNotificationsConsistentWithFinancialStatistics() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        categoryService.createCategory("Премия", INCOME);
        CategoryDto food = createBudget(FOOD, "3000");
        CategoryDto transport = createBudget(TRANSPORT, "700");
        addIncome("2000");
        financeService.addIncome(new BigDecimal("500"), "Премия");
        addExpense(food, "2400");
        addExpense(transport, "750");

        TransactionFilter all = TransactionFilter.all();
        List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(all);
        List<BudgetNotification> expectedBudgets = List.of(budgetAlert(food, "3000", "2400", APPROACHING_LIMIT),
                budgetAlert(transport, "700", "750", LIMIT_EXCEEDED));
        List<BudgetNotification> budgetAlerts = notificationService.getBudgetNotifications();
        assertEquals(expectedBudgets, budgetAlerts);
        for (BudgetNotification alert : budgetAlerts) {
            BudgetSummary budget = budgetService.findBudgetSummary(alert.categoryName()).orElseThrow();
            CategoryStatistics category = statistics.stream()
                    .filter(group -> group.categoryId().equals(alert.categoryId())).findFirst().orElseThrow();
            assertEquals(budget.categoryId(), alert.categoryId());
            assertEquals(budget.categoryName(), alert.categoryName());
            assertEquals(budget.limit(), alert.limit());
            assertEquals(budget.spent(), alert.spent());
            assertEquals(budget.remaining(), alert.remaining());
            assertEquals(0, category.totalAmount().compareTo(alert.spent()));
        }
        FinanceSummary full = financeService.getSummary();
        assertSummary(full, "2500", "3150", "-650");
        assertEquals(full, statisticsService.getSummary(all));
        BalanceNotification balance = notificationService.getBalanceNotification().orElseThrow();
        assertEquals(new BalanceNotification(new BigDecimal("-650"), NEGATIVE), balance);
        assertEquals(full.balance(), balance.balance());

        addIncome("1000");
        FinanceSummary positive = financeService.getSummary();
        assertSummary(positive, "3500", "3150", "350");
        assertEquals(positive, statisticsService.getSummary(all));
        TransactionFilter expenses = new TransactionFilter(null, null, EXPENSE, Set.of());
        assertSummary(statisticsService.getSummary(expenses), ZERO_AMOUNT, "3150", "-3150");
        assertTrue(notificationService.getBalanceNotification().isEmpty());
        assertEquals(expectedBudgets, notificationService.getNotifications());

        TransactionFilter withMissing = new TransactionFilter(null, null, EXPENSE, Set.of(FOOD, "Путешествия"));
        StatisticsResult<FinanceSummary> filtered = statisticsService.getSummaryWithWarnings(withMissing);
        assertSummary(filtered.data(), ZERO_AMOUNT, "2400", "-2400");
        assertTrue(filtered.hasMissingCategories());
        assertEquals(Set.of("Путешествия"), filtered.missingCategoryNames());
        assertTrue(notificationService.getBalanceNotification().isEmpty());
        assertEquals(expectedBudgets, notificationService.getNotifications());
    }

    @Test
    void shouldReflectCategoryRenameWithoutChangingPreviousNotifications() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto food = createBudget(FOOD, "4000");
        addIncome("5000");
        addExpense(food, "3200");
        List<FinancialNotification> before = notificationService.getNotifications();
        List<BudgetNotification> expectedBefore = List.of(budgetAlert(food, "4000", "3200", APPROACHING_LIMIT));
        assertEquals(expectedBefore, before);

        CategoryDto renamed = categoryService.renameCategory(FOOD, GROCERIES);
        assertEquals(new CategoryDto(food.id(), GROCERIES, EXPENSE), renamed);
        List<FinancialNotification> afterRename = notificationService.getNotifications();
        List<BudgetNotification> expectedRenamed = List.of(budgetAlert(renamed, "4000", "3200", APPROACHING_LIMIT));
        assertEquals(expectedRenamed, afterRename);
        assertEquals(expectedBefore, before);

        addExpense(renamed, "800");

        assertEquals(List.of(budgetAlert(renamed, "4000", "4000", LIMIT_REACHED)),
                notificationService.getNotifications());
        assertEquals(expectedBefore, before);
        assertEquals(expectedRenamed, afterRename);
    }

    @Test
    void shouldRetainNotificationsAfterRelogin() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto food = createBudget(FOOD, "4000");
        CategoryDto transport = createBudget(TRANSPORT, "1000");
        addIncome("2500");
        addExpense(food, "3200");
        addExpense(transport, "100");
        List<Transaction> history = financeService.getTransactions();
        FinanceSummary summary = financeService.getSummary();
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        List<FinancialNotification> notifications = notificationService.getNotifications();
        assertEquals(List.of(budgetAlert(food, "4000", "3200", APPROACHING_LIMIT),
                new BalanceNotification(new BigDecimal("-800"), NEGATIVE)), notifications);

        session.clear();
        login("alice");

        assertEquals(history, financeService.getTransactions());
        assertEquals(summary, financeService.getSummary());
        assertEquals(budgets, budgetService.getBudgetSummaries());
        assertEquals(notifications, notificationService.getNotifications());

        addExpense(food, "800");

        assertEquals(List.of(budgetAlert(food, "4000", "4000", LIMIT_REACHED),
                new BalanceNotification(new BigDecimal("-1600"), NEGATIVE)), notificationService.getNotifications());
        assertSummary(financeService.getSummary(), "2500", "4100", "-1600");
    }

    @Test
    void shouldIsolateNotificationsBetweenAccounts() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto aliceFood = createBudget(FOOD, "4000");
        addIncome("5000");
        addExpense(aliceFood, "3200");
        List<BudgetNotification> expectedAlice = List.of(budgetAlert(aliceFood, "4000", "3200", APPROACHING_LIMIT));
        List<FinancialNotification> aliceSnapshot = notificationService.getNotifications();
        assertEquals(expectedAlice, aliceSnapshot);
        assertSummary(financeService.getSummary(), "5000", "3200", "1800");

        session.clear();
        registerAndLogin("bob");
        categoryService.createCategory(SALARY, INCOME);
        CategoryDto bobFood = createBudget(FOOD, "1000");
        addIncome("500");
        addExpense(bobFood, "1500");
        assertNotEquals(aliceFood.id(), bobFood.id());
        List<FinancialNotification> expectedBob = List.of(budgetAlert(bobFood, "1000", "1500", LIMIT_EXCEEDED),
                new BalanceNotification(new BigDecimal("-1000"), NEGATIVE));
        List<FinancialNotification> bobSnapshot = notificationService.getNotifications();
        assertEquals(expectedBob, bobSnapshot);
        assertEquals(expectedAlice, aliceSnapshot);
        assertSummary(financeService.getSummary(), "500", "1500", "-1000");

        session.clear();
        login("alice");

        assertEquals(expectedAlice, notificationService.getNotifications());
        assertEquals(expectedAlice, aliceSnapshot);
        assertEquals(expectedBob, bobSnapshot);
        assertSummary(financeService.getSummary(), "5000", "3200", "1800");
    }

    @Test
    void shouldRejectAllNotificationQueriesOutsideActiveSession() {
        authService.register("alice", password);
        assertQueriesRequireSession();

        login("alice");
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(food, "3200");
        BudgetNotification budget = budgetAlert(food, "4000", "3200", APPROACHING_LIMIT);
        BalanceNotification balance = new BalanceNotification(new BigDecimal("-3200"), NEGATIVE);
        assertEquals(List.of(budget), notificationService.getBudgetNotifications());
        assertEquals(Optional.of(balance), notificationService.getBalanceNotification());
        assertEquals(List.of(budget, balance), notificationService.getNotifications());

        session.clear();
        assertQueriesRequireSession();
    }

    private void registerAndLogin(String username) {
        authService.register(username, password);
        login(username);
    }

    private void login(String username) {
        session.start(authService.login(username, password));
    }

    private CategoryDto createBudget(String name, String limit) {
        CategoryDto category = categoryService.createCategory(name, EXPENSE);
        budgetService.setBudget(name, new BigDecimal(limit));
        return category;
    }

    private void addIncome(String amount) {
        financeService.addIncome(new BigDecimal(amount), SALARY);
    }

    private void addExpense(CategoryDto category, String amount) {
        financeService.addExpense(new BigDecimal(amount), category.name());
    }

    private void assertBudgetState(CategoryDto category, String limit, String spent, String remaining, BudgetStatus status) {
        assertBudgetSummary(category, limit, spent, remaining);
        List<BudgetNotification> alerts = notificationService.getBudgetNotifications();
        assertEquals(List.of(budgetAlert(category, limit, spent, status)), alerts);
        assertEquals(new BigDecimal(remaining), alerts.getFirst().remaining());
    }

    private void assertBudgetSummary(CategoryDto category, String limit, String spent, String remaining) {
        assertEquals(new BudgetSummary(category.id(), category.name(), new BigDecimal(limit), new BigDecimal(spent),
                new BigDecimal(remaining)), budgetService.findBudgetSummary(category.name()).orElseThrow());
    }

    private void assertBalanceState(String income, String expenses, String balance, Optional<BalanceNotification> expected) {
        assertSummary(financeService.getSummary(), income, expenses, balance);
        assertEquals(expected, notificationService.getBalanceNotification());
    }

    private void assertQueriesRequireSession() {
        assertThrows(IllegalStateException.class, notificationService::getBudgetNotifications);
        assertThrows(IllegalStateException.class, notificationService::getBalanceNotification);
        assertThrows(IllegalStateException.class, notificationService::getNotifications);
    }

    private static BudgetNotification budgetAlert(CategoryDto category, String limit, String spent, BudgetStatus status) {
        return new BudgetNotification(category.id(), category.name(), new BigDecimal(limit), new BigDecimal(spent), status);
    }

    private static void assertSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }
}

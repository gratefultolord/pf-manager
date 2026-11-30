package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.BudgetStatus;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;

import static io.github.gratefultolord.finance.core.model.BalanceStatus.NEGATIVE;
import static io.github.gratefultolord.finance.core.model.BalanceStatus.ZERO;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.APPROACHING_LIMIT;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.LIMIT_EXCEEDED;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.LIMIT_REACHED;
import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationServiceTest {
    private static final String FOOD = "Еда";
    private static final String SALARY = "Зарплата";
    private static final String PASSWORD_HASH = "example-hash";

    private final UserSession session = new UserSession();
    private final BudgetService budgetService = new BudgetService(session);
    private final FinanceService financeService = new FinanceService(session);
    private final CategoryService categoryService = new CategoryService(session);
    private final NotificationService service = new NotificationService(budgetService, financeService);

    @Test
    void shouldRejectNullBudgetService() {
        assertThrows(NullPointerException.class, () -> new NotificationService(null, financeService));
    }

    @Test
    void shouldRejectNullFinanceService() {
        assertThrows(NullPointerException.class, () -> new NotificationService(budgetService, null));
    }

    @Test
    void shouldReturnNoBudgetNotificationsWithoutBudgets() {
        startSession();
        categoryService.createCategory(FOOD, EXPENSE);
        addExpense(FOOD, "3200");

        assertEquals(List.of(), service.getBudgetNotifications());
    }

    @Test
    void shouldReturnNoNotificationForUnusedBudget() {
        startSession();
        createBudget(FOOD, "4000");

        assertEquals(List.of(), service.getBudgetNotifications());
    }

    @Test
    void shouldReturnNoNotificationBelowWarningThreshold() {
        startSession();
        createBudget(FOOD, "4000");
        addExpense(FOOD, "3199.999999");

        assertEquals(List.of(), service.getBudgetNotifications());
    }

    @ParameterizedTest
    @CsvSource({
            "3200, APPROACHING_LIMIT",
            "3600, APPROACHING_LIMIT",
            "4000, LIMIT_REACHED",
            "4000.000001, LIMIT_EXCEEDED"
    })
    void shouldReturnOneBudgetNotificationWithExpectedStatus(String spent, BudgetStatus status) {
        startSession();
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(FOOD, spent);

        assertEquals(List.of(budgetNotification(food, "4000", spent, status)), service.getBudgetNotifications());
    }

    @Test
    void shouldKeepBudgetNotificationsSortedIgnoringCase() {
        startSession();
        CategoryDto zulu = createBudget("Zulu", "100");
        CategoryDto bravo = createBudget("Bravo", "100");
        CategoryDto alpha = createBudget("alpha", "100");
        addExpense(zulu.name(), "200");
        addExpense(bravo.name(), "100");
        addExpense(alpha.name(), "80");

        assertEquals(List.of(budgetNotification(alpha, "100", "80", APPROACHING_LIMIT),
                budgetNotification(bravo, "100", "100", LIMIT_REACHED),
                budgetNotification(zulu, "100", "200", LIMIT_EXCEEDED)), service.getBudgetNotifications());
    }

    @Test
    void shouldPreserveExactFractionalBudgetAmounts() {
        startSession();
        CategoryDto food = createBudget(FOOD, "0.0300");
        addExpense(FOOD, "0.010");
        addExpense(FOOD, "0.01400");

        assertEquals(List.of(budgetNotification(food, "0.0300", "0.02400", APPROACHING_LIMIT)),
                service.getBudgetNotifications());
    }

    @Test
    void shouldReturnNoNotificationsForPositiveBalanceAndNormalBudget() {
        startSessionWithSalary();
        createBudget(FOOD, "4000");
        addIncome("5000");
        addExpense(FOOD, "200");

        assertEquals(Optional.empty(), service.getBalanceNotification());
        assertEquals(List.of(), service.getNotifications());
    }

    @Test
    void shouldReturnZeroBalanceNotificationForEmptyWallet() {
        startSession();

        assertEquals(Optional.of(new BalanceNotification(BigDecimal.ZERO, ZERO)), service.getBalanceNotification());
    }

    @Test
    void shouldReturnZeroBalanceNotificationWhenNonzeroIncomeAndExpensesMatch() {
        startSessionWithSalary();
        categoryService.createCategory(FOOD, EXPENSE);
        addIncome("200.00");
        addExpense(FOOD, "200");

        assertEquals(Optional.of(new BalanceNotification(new BigDecimal("0.00"), ZERO)),
                service.getBalanceNotification());
    }

    @ParameterizedTest
    @ValueSource(strings = {"800", "0.0001000000000000000100"})
    void shouldReturnOnlyExactNegativeBalanceNotificationWithUnusedBudget(String spent) {
        startSession();
        createBudget(FOOD, "4000");
        categoryService.createCategory("Связь", EXPENSE);
        addExpense("Связь", spent);
        BalanceNotification expected = new BalanceNotification(new BigDecimal(spent).negate(), NEGATIVE);

        assertEquals(Optional.of(expected), service.getBalanceNotification());
        assertEquals(List.of(expected), service.getNotifications());
    }

    @Test
    void shouldReturnOnlyBudgetNotificationsWhenBalanceIsPositive() {
        startSessionWithSalary();
        CategoryDto food = createBudget(FOOD, "4000");
        addIncome("5000");
        addExpense(FOOD, "3200");

        assertEquals(List.of(budgetNotification(food, "4000", "3200", APPROACHING_LIMIT)),
                service.getNotifications());
    }

    @Test
    void shouldCombineMixedBudgetNotificationsAndPutBalanceLast() {
        startSessionWithSalary();
        CategoryDto transport = createBudget("Транспорт", "1500");
        CategoryDto health = createBudget("Здоровье", "2000");
        CategoryDto leisure = createBudget("Развлечения", "1000");
        CategoryDto food = createBudget(FOOD, "4000");
        categoryService.createCategory("Связь", EXPENSE);
        addIncome("5000");
        addExpense(FOOD, "3200");
        addExpense(health.name(), "200");
        addExpense(leisure.name(), "1500");
        addExpense(transport.name(), "1500");
        addExpense("Связь", "100");

        BudgetNotification foodNotification = budgetNotification(food, "4000", "3200", APPROACHING_LIMIT);
        BudgetNotification leisureNotification = budgetNotification(leisure, "1000", "1500", LIMIT_EXCEEDED);
        BudgetNotification transportNotification = budgetNotification(transport, "1500", "1500", LIMIT_REACHED);
        BalanceNotification balanceNotification = new BalanceNotification(new BigDecimal("-1500"), NEGATIVE);
        assertEquals(new FinanceSummary(new BigDecimal("5000"), new BigDecimal("6500"), new BigDecimal("-1500")),
                financeService.getSummary());
        assertEquals(List.of(foodNotification, leisureNotification, transportNotification), service.getBudgetNotifications());
        assertEquals(Optional.of(balanceNotification), service.getBalanceNotification());
        assertEquals(List.of(foodNotification, leisureNotification, transportNotification, balanceNotification),
                service.getNotifications());

        List<FinancialNotification> specializedResults = new ArrayList<>(service.getBudgetNotifications());
        service.getBalanceNotification().ifPresent(specializedResults::add);
        assertEquals(specializedResults, service.getNotifications());
    }

    @Test
    void shouldCreateAndUpdateBudgetNotificationAsExpensesAccumulate() {
        startSession();
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(FOOD, "3199");
        assertEquals(List.of(), service.getBudgetNotifications());

        addExpense(FOOD, "1");
        assertEquals(List.of(budgetNotification(food, "4000", "3200", APPROACHING_LIMIT)),
                service.getBudgetNotifications());

        addExpense(FOOD, "800");
        assertEquals(List.of(budgetNotification(food, "4000", "4000", LIMIT_REACHED)),
                service.getBudgetNotifications());

        addExpense(FOOD, "1");
        assertEquals(List.of(budgetNotification(food, "4000", "4001", LIMIT_EXCEEDED)),
                service.getBudgetNotifications());
    }

    @Test
    void shouldRemoveAndRestoreBudgetNotificationWhenLimitChanges() {
        startSession();
        CategoryDto food = createBudget(FOOD, "1000");
        addExpense(FOOD, "1000");
        assertEquals(List.of(budgetNotification(food, "1000", "1000", LIMIT_REACHED)),
                service.getBudgetNotifications());

        budgetService.setBudget(FOOD, new BigDecimal("2000"));
        assertEquals(List.of(), service.getBudgetNotifications());

        budgetService.setBudget(FOOD, new BigDecimal("500"));
        assertEquals(List.of(budgetNotification(food, "500", "1000", LIMIT_EXCEEDED)),
                service.getBudgetNotifications());
    }

    @Test
    void shouldUpdateBalanceNotificationAfterIncomeUntilBalanceBecomesPositive() {
        startSessionWithSalary();
        categoryService.createCategory(FOOD, EXPENSE);
        addExpense(FOOD, "100");
        assertEquals(Optional.of(new BalanceNotification(new BigDecimal("-100"), NEGATIVE)),
                service.getBalanceNotification());

        addIncome("100");
        assertEquals(Optional.of(new BalanceNotification(BigDecimal.ZERO, ZERO)), service.getBalanceNotification());

        addIncome("1");
        assertEquals(Optional.empty(), service.getBalanceNotification());
    }

    @Test
    void shouldReflectCategoryRenameAndKeepPreviousNotificationsUnchanged() {
        startSessionWithSalary();
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(FOOD, "3200");
        List<BudgetNotification> budgetsBefore = service.getBudgetNotifications();
        Optional<BalanceNotification> balanceBefore = service.getBalanceNotification();
        List<FinancialNotification> combinedBefore = service.getNotifications();

        CategoryDto renamed = categoryService.renameCategory(FOOD, "Продукты");
        addExpense(renamed.name(), "800");
        addIncome("5000");

        BudgetNotification after = budgetNotification(renamed, "4000", "4000", LIMIT_REACHED);
        assertEquals(food.id(), after.categoryId());
        assertEquals(List.of(after), service.getBudgetNotifications());
        assertEquals(List.of(after), service.getNotifications());
        BudgetNotification original = budgetNotification(food, "4000", "3200", APPROACHING_LIMIT);
        BalanceNotification originalBalance = new BalanceNotification(new BigDecimal("-3200"), NEGATIVE);
        assertEquals(List.of(original), budgetsBefore);
        assertEquals(Optional.of(originalBalance), balanceBefore);
        assertEquals(List.of(original, originalBalance), combinedBefore);
    }

    @Test
    void shouldReturnUnmodifiableNotificationLists() {
        startSession();
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(FOOD, "4000");
        List<BudgetNotification> budgets = service.getBudgetNotifications();
        List<FinancialNotification> combined = service.getNotifications();

        assertThrows(UnsupportedOperationException.class, budgets::removeFirst);
        assertThrows(UnsupportedOperationException.class, combined::removeLast);
        BudgetNotification expected = budgetNotification(food, "4000", "4000", LIMIT_REACHED);
        assertEquals(List.of(expected), budgets);
        assertEquals(List.of(expected, new BalanceNotification(new BigDecimal("-4000"), NEGATIVE)), combined);
    }

    @Test
    void shouldReturnEquivalentResultsWithoutChangingFinancialState() {
        startSession();
        CategoryDto food = createBudget(FOOD, "4000");
        addExpense(FOOD, "3200");
        List<Transaction> history = financeService.getTransactions();
        List<CategoryDto> categories = categoryService.getCategories();
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        FinanceSummary summary = financeService.getSummary();

        List<BudgetNotification> budgetNotifications = service.getBudgetNotifications();
        Optional<BalanceNotification> balanceNotification = service.getBalanceNotification();
        List<FinancialNotification> notifications = service.getNotifications();

        assertEquals(List.of(budgetNotification(food, "4000", "3200", APPROACHING_LIMIT)), budgetNotifications);
        assertEquals(budgetNotifications, service.getBudgetNotifications());
        assertEquals(balanceNotification, service.getBalanceNotification());
        assertEquals(notifications, service.getNotifications());
        assertEquals(history, financeService.getTransactions());
        assertEquals(categories, categoryService.getCategories());
        assertEquals(budgets, budgetService.getBudgetSummaries());
        assertEquals(summary, financeService.getSummary());
    }

    @Test
    void shouldRejectAllQueriesWithoutActiveSession() {
        assertQueriesRequireSession();
    }

    @Test
    void shouldRejectAllQueriesAfterSessionEnds() {
        startSession();
        assertEquals(List.of(new BalanceNotification(BigDecimal.ZERO, ZERO)), service.getNotifications());

        session.clear();

        assertQueriesRequireSession();
    }

    @Test
    void shouldIsolateNotificationsAcrossAliceBobAliceSessionSwitch() {
        User alice = User.create("alice", PASSWORD_HASH);
        session.start(alice);
        CategoryDto aliceFood = createBudget(FOOD, "4000");
        addExpense(FOOD, "3200");
        BudgetNotification aliceBudget = budgetNotification(aliceFood, "4000", "3200", APPROACHING_LIMIT);
        BalanceNotification aliceBalance = new BalanceNotification(new BigDecimal("-3200"), NEGATIVE);
        assertEquals(List.of(aliceBudget, aliceBalance), service.getNotifications());

        session.clear();
        session.start(User.create("bob", PASSWORD_HASH));
        CategoryDto bobFood = createBudget(FOOD, "100");
        categoryService.createCategory(SALARY, INCOME);
        addIncome("200");
        addExpense(FOOD, "150");
        assertEquals(List.of(budgetNotification(bobFood, "100", "150", LIMIT_EXCEEDED)), service.getNotifications());
        assertEquals(Optional.empty(), service.getBalanceNotification());

        session.clear();
        session.start(alice);
        assertEquals(List.of(aliceBudget), service.getBudgetNotifications());
        assertEquals(Optional.of(aliceBalance), service.getBalanceNotification());
        assertEquals(List.of(aliceBudget, aliceBalance), service.getNotifications());
    }

    private void startSession() {
        session.start(User.create("alice", PASSWORD_HASH));
    }

    private void startSessionWithSalary() {
        startSession();
        categoryService.createCategory(SALARY, INCOME);
    }

    private CategoryDto createBudget(String name, String limit) {
        CategoryDto category = categoryService.createCategory(name, EXPENSE);
        budgetService.setBudget(name, new BigDecimal(limit));
        return category;
    }

    private void addIncome(String amount) {
        financeService.addIncome(new BigDecimal(amount), SALARY);
    }

    private void addExpense(String category, String amount) {
        financeService.addExpense(new BigDecimal(amount), category);
    }

    private void assertQueriesRequireSession() {
        assertThrows(IllegalStateException.class, service::getBudgetNotifications);
        assertThrows(IllegalStateException.class, service::getBalanceNotification);
        assertThrows(IllegalStateException.class, service::getNotifications);
    }

    private static BudgetNotification budgetNotification(CategoryDto category, String limit, String spent,
                                                         BudgetStatus status) {
        return new BudgetNotification(category.id(), category.name(), new BigDecimal(limit), new BigDecimal(spent), status);
    }
}

package io.github.gratefultolord.finance.cli;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinancialCommandsTest {
    private static final String SALARY = "Зарплата";
    private static final String FOOD = "Еда";
    private static final String TRANSPORT = "Транспорт";
    private static final String WARNINGS = "Предупреждение: категории не найдены: ";

    private final UserSession session = new UserSession();
    private final FinanceService finance = new FinanceService(session);
    private final CategoryService categories = new CategoryService(session);
    private final BudgetService budgets = new BudgetService(session);
    private final StatisticsService statistics = new StatisticsService(session);
    private final NotificationService notifications = new NotificationService(budgets, finance);

    @BeforeEach
    void startSession() {
        session.start(User.create("alice", "example-hash"));
    }

    @Test
    void shouldAddIncomeUsingOnlyIncomeCategoriesAndPreservePrecision() {
        CategoryDto salary = categories.createCategory(SALARY, INCOME);
        categories.createCategory(FOOD, EXPENSE);

        String output = run(FinancialCommands::addIncome, "2", "1", "0", "1e2", "12,000000000000000001");

        assertContains(output, "1. Зарплата | Доход", "Введите целое число от 0 до 1.",
                "Введите положительную сумму", "Доход добавлен.");
        assertFalse(output.contains(FOOD));
        assertFalse(output.contains("оповещений нет"));
        Transaction income = finance.getTransactions().getFirst();
        assertEquals(1, finance.getTransactions().size());
        assertEquals(salary.id(), income.getCategoryId());
        assertEquals(INCOME, income.getType());
        assertEquals(new BigDecimal("12.000000000000000001"), income.getAmount());
    }

    @Test
    void shouldAddExpenseUsingOnlyExpenseCategoriesAndShowAlertsWithNegativeBalance() {
        categories.createCategory(SALARY, INCOME);
        CategoryDto food = categories.createCategory(FOOD, EXPENSE);
        budgets.setBudget(FOOD, BigDecimal.ONE);

        String output = run(FinancialCommands::addExpense, "1", "2.125");

        assertInOrder(output, "1. Еда | Расход", "Расход добавлен.", "Лимит превышен",
                "Превышение: 1.125", "Отрицательный баланс: -2.125");
        assertFalse(output.contains(SALARY));
        Transaction expense = finance.getTransactions().getFirst();
        assertEquals(food.id(), expense.getCategoryId());
        assertEquals(EXPENSE, expense.getType());
        assertEquals(new BigDecimal("-2.125"), finance.getSummary().balance());
    }

    @Test
    void shouldShowUpdatedAlertsAfterIncome() {
        categories.createCategory(SALARY, INCOME);
        categories.createCategory(FOOD, EXPENSE);
        budgets.setBudget(FOOD, new BigDecimal("4"));
        finance.addExpense(new BigDecimal("4"), FOOD);

        assertInOrder(run(FinancialCommands::addIncome, "1", "4"),
                "Доход добавлен.", "Лимит исчерпан", "Нулевой баланс: 0.00");
    }

    @Test
    void shouldCancelTransactionAndDeclineCategoryCreation() {
        categories.createCategory(SALARY, INCOME);

        assertContains(run(FinancialCommands::addIncome, "0"), "0. Отмена");
        assertContains(run(FinancialCommands::addExpense, "нет"), "Нет подходящих категорий", "Создать категорию?");
        assertEquals(List.of(SALARY), categories.getCategories().stream().map(CategoryDto::name).toList());
        assertTrue(finance.getTransactions().isEmpty());
    }

    @Test
    void shouldCreateCategoryWithConsentAndUseItForExpense() {
        String output = run(FinancialCommands::addExpense, "да", "  Еда  ", "1", "5");

        assertInOrder(output, "Создать категорию?", "Категория «Еда» создана.", "1. Еда | Расход", "Расход добавлен.");
        CategoryDto food = categories.findCategoryByName(FOOD).orElseThrow();
        assertEquals(EXPENSE, food.type());
        assertEquals(food.id(), finance.getTransactions().getFirst().getCategoryId());
    }

    @Test
    void shouldKeepExplicitlyCreatedCategoryAfterCancellationOrEofWithoutTransaction() {
        run(FinancialCommands::addIncome, "да", SALARY, "0");
        StringWriter output = new StringWriter();
        FinancialCommands command = commands(new StringReader("да\nЕда\n1"), output);

        assertThrows(EndOfInputException.class, command::addExpense);
        assertTrue(finance.getTransactions().isEmpty());
        assertEquals(INCOME, categories.findCategoryByName(SALARY).orElseThrow().type());
        assertEquals(EXPENSE, categories.findCategoryByName(FOOD).orElseThrow().type());
        assertFalse(output.toString().contains("Расход добавлен."));
    }

    @ParameterizedTest
    @CsvSource({"0,0,0.00", "12.345,2,10.345", "2,2,0.00", "1,2,-1.00"})
    void shouldShowFinanceSummaryWithFormattedBalance(String income, String expense, String expected) {
        categories.createCategory(SALARY, INCOME);
        categories.createCategory(FOOD, EXPENSE);
        if (!income.equals("0")) {
            finance.addIncome(new BigDecimal(income), SALARY);
        }
        if (!expense.equals("0")) {
            finance.addExpense(new BigDecimal(expense), FOOD);
        }

        assertContains(run(FinancialCommands::showFinanceSummary), "=== Финансовая сводка ===",
                "Общие доходы: " + ConsoleFormatter.formatAmount(new BigDecimal(income)),
                "Общие расходы: " + ConsoleFormatter.formatAmount(new BigDecimal(expense)), "Баланс: " + expected);
    }

    @Test
    void shouldShowEmptyHistoryAndThenUseCurrentCategoryNamesInInsertionOrder() {
        assertContains(run(FinancialCommands::showTransactionHistory), "=== История транзакций ===", "Транзакций нет.");
        CategoryDto salary = categories.createCategory(SALARY, INCOME);
        CategoryDto food = categories.createCategory(FOOD, EXPENSE);
        addDatedTransaction(salary, "5000", "2024-02-01");
        addDatedTransaction(food, "12.345", "2024-01-31");
        categories.renameCategory(FOOD, "Продукты");

        String output = run(FinancialCommands::showTransactionHistory);

        assertInOrder(output, "01.02.2024 12:30:45 | Доход | Зарплата | 5000.00",
                "31.01.2024 12:30:45 | Расход | Продукты | 12.345");
        assertFalse(output.contains(FOOD));
    }

    @Test
    void shouldListCreateAndRenameCategoriesAndContinueAfterDuplicateNames() {
        assertContains(run(FinancialCommands::manageCategories, "1", "0"), "Категорий пока нет.");
        String created = run(FinancialCommands::manageCategories,
                "2", SALARY, "1", "2", "Отмена", "0", "2", " ", FOOD, "2", "2", "еда", "2", "1", "0");
        CategoryDto food = categories.findCategoryByName(FOOD).orElseThrow();
        finance.addExpense(new BigDecimal("9.99"), FOOD);
        budgets.setBudget(FOOD, BigDecimal.TEN);
        List<Transaction> previousHistory = finance.getTransactions();

        String renamed = run(FinancialCommands::manageCategories,
                "3", "0", "3", "1", SALARY, "3", "1", "Продукты", "1", "0");

        assertInOrder(created, "Категория «Зарплата» создана.", "Ввод не должен быть пустым.",
                "Категория «Еда» создана.", "Категория с таким названием уже существует.", "Еда | Расход",
                "Зарплата | Доход");
        assertTrue(categories.findCategoryByName("Отмена").isEmpty());
        assertInOrder(renamed, "Категория с таким названием уже существует.",
                "Категория «Еда» переименована в «Продукты».");
        assertEquals(food.id(), categories.findCategoryByName("Продукты").orElseThrow().id());
        assertTrue(categories.findCategoryByName(FOOD).isEmpty());
        assertEquals(food.id(), previousHistory.getFirst().getCategoryId());
        assertEquals(previousHistory, finance.getTransactions());
        assertEquals(food.id(), budgets.findBudgetSummary("Продукты").orElseThrow().categoryId());
    }

    @Test
    void shouldHandleMissingExpenseCategoriesAndUnconfiguredBudgets() {
        categories.createCategory(SALARY, INCOME);
        assertContains(run(FinancialCommands::manageBudgets, "1", "2", "3", "0"),
                "Сначала создайте расходную категорию.", "Бюджеты пока не установлены.");
        categories.createCategory(FOOD, EXPENSE);

        String output = run(FinancialCommands::manageBudgets, "3", "1", "0");

        assertContains(output, "Для категории «Еда» бюджет не установлен.");
        assertFalse(output.contains(SALARY));
        assertTrue(budgets.getBudgetSummaries().isEmpty());
    }

    @Test
    void shouldSetAndReduceBudgetAndShowCurrentSummaryAndAlerts() {
        categories.createCategory(SALARY, INCOME);
        categories.createCategory(FOOD, EXPENSE);
        finance.addIncome(new BigDecimal("5000"), SALARY);
        finance.addExpense(new BigDecimal("3200"), FOOD);

        String output = run(FinancialCommands::manageBudgets, "1", "1", "0", "4000", "1", "1", "3000", "0");

        assertInOrder(output, "Введите положительную сумму", "Бюджет сохранён.",
                "Еда | Лимит: 4000.00 | Потрачено: 3200.00 | Остаток: 800.00 | Приближение к лимиту",
                "Бюджет «Еда»: Приближение к лимиту", "Бюджет сохранён.",
                "Еда | Лимит: 3000.00 | Потрачено: 3200.00 | Остаток: -200.00 | Лимит превышен",
                "Превышение: 200.00");
        assertFalse(output.contains(SALARY));
        assertEquals(new BigDecimal("3000"), budgets.findBudgetSummary(FOOD).orElseThrow().limit());
    }

    @Test
    void shouldShowEveryBudgetStateAndPreserveServiceOrder() {
        budgetWithExpense("Аренда", "100", "100");
        budgetWithExpense(FOOD, "100", "40");
        budgetWithExpense("Здоровье", "100", "0");
        budgetWithExpense(TRANSPORT, "100", "101");
        categories.createCategory("Связь", EXPENSE);
        String output = run(FinancialCommands::manageBudgets, "2", "3", "1", "0");

        assertInOrder(output, "Аренда | Лимит: 100.00 | Потрачено: 100.00 | Остаток: 0.00 | Лимит исчерпан",
                "Еда | Лимит: 100.00 | Потрачено: 40.00 | Остаток: 60.00 | В пределах бюджета",
                "Здоровье | Лимит: 100.00 | Потрачено: 0.00 | Остаток: 100.00 | В пределах бюджета",
                "Транспорт | Лимит: 100.00 | Потрачено: 101.00 | Остаток: -1.00 | Лимит превышен");
        assertEquals(2, output.lines().filter(line -> line.contains("Аренда | Лимит:")).count());
        assertFalse(output.contains("Связь | Лимит:"));
    }

    @Test
    void shouldLeaveBudgetUnchangedOnCancellationAndIncompleteInput() {
        budgetWithExpense(FOOD, "4000", "3200");
        List<BudgetSummary> before = budgets.getBudgetSummaries();
        run(FinancialCommands::manageBudgets, "1", "0", "0");
        FinancialCommands command = commands(new StringReader("1\n1\n-1"), new StringWriter());

        assertThrows(EndOfInputException.class, command::manageBudgets);
        assertEquals(before, budgets.getBudgetSummaries());
    }

    @Test
    void shouldShowUnfilteredHistoryAndFilterByTypeOrOneCategory() {
        prepareStatistics();

        String all = run(FinancialCommands::showStatistics, "1", "", "", "", "1", "", "0");
        String income = run(FinancialCommands::showStatistics, "1", "", "", "1", "1", "", "0");
        String food = run(FinancialCommands::showStatistics, "1", "", "", "0", "1", FOOD, "0");

        assertInOrder(all, "=== Отфильтрованная история транзакций ===", "| Расход | Еда | 50.00",
                "| Расход | Еда | 320.25", "| Расход | Транспорт | 150.00", "| Доход | Зарплата | 1000.00",
                "| Расход | Еда | 80.00");
        assertContains(income, "| Доход | Зарплата | 1000.00");
        assertFalse(income.contains("| Расход |"));
        assertContains(food, "| Расход | Еда | 50.00", "| Расход | Еда | 320.25", "| Расход | Еда | 80.00");
        assertFalse(food.contains("| Расход | Транспорт |"));
        assertFalse(all.contains(WARNINGS));
    }

    @Test
    void shouldRetryReversedDatesAndApplyInclusiveCombinedFilter() {
        prepareStatistics();
        String output = run(FinancialCommands::showStatistics, "1", "2024-02-01", "2024-01-01",
                "2024-01-01", "2024-01-02", "2", "1", "Еда, Транспорт", "0");

        assertInOrder(output, "Начальная дата не может быть позже конечной.",
                "01.01.2024 12:30:45 | Расход | Еда | 320.25", "02.01.2024 12:30:45 | Расход | Транспорт | 150.00");
        assertFalse(output.contains("| Доход |"));
        assertFalse(output.contains("| Расход | Еда | 50.00"));
        assertFalse(output.contains("| Расход | Еда | 80.00"));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void shouldKeepPartialResultsAndSortMissingCategoriesForEveryStatisticsCommand(int action) {
        prepareStatistics();
        String output = run(FinancialCommands::showStatistics, Integer.toString(action), "2024-01-01",
                "2024-01-02", "2", "1", "Связь, Транспорт, Путешествия, Еда", "0");

        assertContains(output, WARNINGS + "Путешествия, Связь.");
        switch (action) {
            case 1 -> assertInOrder(output, "| Расход | Еда | 320.25", "| Расход | Транспорт | 150.00", WARNINGS);
            case 2 -> {
                assertInOrder(output, "Доходы выборки: 0.00", "Расходы выборки: 470.25",
                        "Финансовый результат выборки: -470.25", WARNINGS);
                assertFalse(output.contains("Баланс:"));
            }
            case 3 -> assertInOrder(output, "Еда | Расход | 320.25", "Транспорт | Расход | 150.00", WARNINGS);
            default -> throw new AssertionError(action);
        }
    }

    @ParameterizedTest
    @CsvSource({"1, Транзакций нет.", "2, Финансовый результат выборки: 0.00", "3, В выборке нет операций по категориям."})
    void shouldShowEmptyResultWithWarningWhenEveryCategoryIsMissing(String action, String expected) {
        prepareStatistics();

        assertInOrder(run(FinancialCommands::showStatistics, action, "", "", "0", "1", "Путешествия", "0"),
                expected, WARNINGS + "Путешествия.");
    }

    @Test
    void shouldNotWarnAboutExistingCategoryWithoutTransactionsInPeriod() {
        prepareStatistics();
        String output = run(FinancialCommands::showStatistics, "1", "2024-01-02", "2024-01-02", "0", "1", FOOD, "0");

        assertContains(output, "Транзакций нет.");
        assertFalse(output.contains(WARNINGS));
    }

    @Test
    void shouldReadCategoryWithCommaInExactModeAndTreatEmptyInputAsAllCategories() {
        prepareStatistics();
        String name = "Кафе, рестораны";
        categories.createCategory(name, EXPENSE);
        finance.addExpense(new BigDecimal("27.50"), name);

        String exact = run(FinancialCommands::showStatistics, "3", "", "", "2", "2", "  Кафе, рестораны  ", "", "0");
        String all = run(FinancialCommands::showStatistics, "3", "", "", "2", "2", "", "0");

        assertContains(exact, "Кафе, рестораны | Расход | 27.50");
        assertFalse(exact.contains("Транспорт | Расход | 150.00"));
        assertFalse(exact.contains(WARNINGS));
        assertContains(all, "Кафе, рестораны | Расход | 27.50", "Транспорт | Расход | 150.00");
    }

    @Test
    void shouldDisambiguateUnknownCategoryNamesWithEmbeddedCommas() {
        String output = run(FinancialCommands::showStatistics, "3", "", "", "0", "2",
                "Дом, ремонт", "Связь", "", "0");

        assertContains(output, WARNINGS + "«Дом, ремонт», Связь.");
    }

    @Test
    void shouldShowNoAlertsForHealthyFinancesAndZeroBalanceAlertForEmptyWallet() {
        assertContains(run(FinancialCommands::showNotifications), "Нулевой баланс: 0.00");
        categories.createCategory(SALARY, INCOME);
        finance.addIncome(BigDecimal.ONE, SALARY);
        assertContains(run(FinancialCommands::showNotifications), "Активных финансовых оповещений нет.");
    }

    @Test
    void shouldShowAllActiveBudgetAlertsInOrderThenExactBalanceAlert() {
        budgetWithExpense(TRANSPORT, "1500", "1500.000");
        budgetWithExpense("Хобби", "100", "100.000001");
        budgetWithExpense(FOOD, "4000", "3200");

        assertInOrder(run(FinancialCommands::showNotifications), "Бюджет «Еда»: Приближение к лимиту",
                "Бюджет «Транспорт»: Лимит исчерпан", "Потрачено: 1500.000",
                "Бюджет «Хобби»: Лимит превышен", "Превышение: 0.000001",
                "Отрицательный баланс: -4800.000001");
    }

    @Test
    void shouldKeepFinancialStateAcrossRepeatedReadCommands() {
        prepareStatistics();
        budgets.setBudget(FOOD, new BigDecimal("400"));
        List<Transaction> history = finance.getTransactions();
        List<CategoryDto> categorySnapshot = categories.getCategories();
        List<BudgetSummary> budgetSnapshot = budgets.getBudgetSummaries();
        FinanceSummary summary = finance.getSummary();

        for (int repeat = 0; repeat < 2; repeat++) {
            run(FinancialCommands::showFinanceSummary);
            run(FinancialCommands::showTransactionHistory);
            run(FinancialCommands::manageCategories, "1", "0");
            run(FinancialCommands::manageBudgets, "2", "3", "1", "0");
            run(FinancialCommands::showStatistics, "2", "", "", "0", "1", "", "0");
            run(FinancialCommands::showNotifications);
        }

        assertEquals(history, finance.getTransactions());
        assertEquals(categorySnapshot, categories.getCategories());
        assertEquals(budgetSnapshot, budgets.getBudgetSummaries());
        assertEquals(summary, finance.getSummary());
    }

    @Test
    void shouldPropagateIoErrorsAndEofInNestedMenus() {
        FinancialCommands empty = commands(new StringReader(""), new StringWriter());
        assertThrows(EndOfInputException.class, empty::manageCategories);
        assertThrows(EndOfInputException.class, empty::manageBudgets);
        assertThrows(EndOfInputException.class, empty::showStatistics);

        IOException failure = new IOException("read failed");
        StringReader reader = new StringReader("") {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw failure;
            }
        };
        FinancialCommands failing = commands(reader, new StringWriter());
        assertSame(failure, assertThrows(UncheckedIOException.class, failing::manageBudgets).getCause());
    }

    private void budgetWithExpense(String name, String limit, String expense) {
        categories.createCategory(name, EXPENSE);
        budgets.setBudget(name, new BigDecimal(limit));
        if (!expense.equals("0")) {
            finance.addExpense(new BigDecimal(expense), name);
        }
    }

    private void prepareStatistics() {
        CategoryDto salary = categories.createCategory(SALARY, INCOME);
        CategoryDto food = categories.createCategory(FOOD, EXPENSE);
        CategoryDto transport = categories.createCategory(TRANSPORT, EXPENSE);
        addDatedTransaction(food, "50", "2023-12-31");
        addDatedTransaction(food, "320.25", "2024-01-01");
        addDatedTransaction(transport, "150", "2024-01-02");
        addDatedTransaction(salary, "1000", "2024-01-02");
        addDatedTransaction(food, "80", "2024-01-03");
    }

    private void addDatedTransaction(CategoryDto category, String amount, String date) {
        Transaction transaction = new Transaction(UUID.randomUUID(), new BigDecimal(amount), category.type(),
                category.id(), LocalDate.parse(date).atTime(12, 30, 45));
        session.requireCurrentUser().getWallet().addTransaction(transaction);
    }

    private String run(Consumer<FinancialCommands> action, String... lines) {
        StringWriter output = new StringWriter();
        action.accept(commands(new StringReader(String.join("\n", lines)), output));
        return output.toString();
    }

    private FinancialCommands commands(StringReader reader, StringWriter writer) {
        return new FinancialCommands(new ConsoleIO(reader, writer), finance, categories, budgets, statistics,
                notifications);
    }

    private static void assertContains(String output, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(output.contains(fragment), () -> "Expected output to contain: " + fragment);
        }
    }

    private static void assertInOrder(String output, String... fragments) {
        int next = 0;
        for (String fragment : fragments) {
            int position = output.indexOf(fragment, next);
            assertTrue(position >= 0, () -> "Expected output in order: " + fragment);
            next = position + fragment.length();
        }
    }
}

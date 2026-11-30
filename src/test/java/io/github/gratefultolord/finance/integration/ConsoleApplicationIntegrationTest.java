package io.github.gratefultolord.finance.integration;

import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.cli.ConsoleApplication;
import io.github.gratefultolord.finance.cli.ConsoleIO;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.BalanceStatus.NEGATIVE;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.APPROACHING_LIMIT;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.LIMIT_EXCEEDED;
import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleApplicationIntegrationTest {
    private static final String PASSWORD = "cli-integration-only-password";
    private static final String FOOD = "Еда";
    private static final String TRANSPORT = "Транспорт";
    private static final String SALARY = "Зарплата";
    private static final String ACCOUNT_MENU = "=== Личный кабинет ===";
    private static final String STATISTICS_MENU = "=== Статистика ===";
    private static final String WARNING = "Предупреждение: категории не найдены: ";
    private static final String FINISHED = "Работа программы завершена.";

    private final UserRepository repository = new InMemoryUserRepository();
    private final AuthService auth = new AuthService(repository, new Pbkdf2PasswordHasher());
    private final UserSession session = new UserSession();
    private final FinanceService finance = new FinanceService(session);
    private final CategoryService categories = new CategoryService(session);
    private final BudgetService budgets = new BudgetService(session);
    private final StatisticsService statistics = new StatisticsService(session);
    private final NotificationService notifications = new NotificationService(budgets, finance);

    @Test
    void shouldCompleteFinancialWorkflowAndPersistStateAcrossLogin() {
        String output = run("1", "Alice", PASSWORD, PASSWORD, "2", "Alice", PASSWORD,
                "5", "2", SALARY, "1", "2", FOOD, "2", "2", TRANSPORT, "2", "0",
                "1", "1", "5000", "6", "1", "1", "4000", "0", "2", "1", "3200",
                "6", "1", "2", "1000", "0", "2", "2", "1500",
                "3", "4", "6", "2", "0", "7", "3", "", "", "2", "1", "Еда, Транспорт", "0", "8", "0", "0");

        assertInOrder(output, "Регистрация завершена.", "Вы вошли в аккаунт.", "=== Финансовая сводка ===",
                "Общие доходы: 5000.00", "Общие расходы: 4700.00", "Баланс: 300.00",
                "=== История транзакций ===", "Доход | Зарплата | 5000.00", "Расход | Еда | 3200.00",
                "Расход | Транспорт | 1500.00", "Еда | Лимит: 4000.00", "Транспорт | Лимит: 1000.00",
                "=== Статистика по категориям ===", "Еда | Расход | 3200.00", "Транспорт | Расход | 1500.00");
        assertInOrder(output.substring(output.lastIndexOf("=== Финансовые оповещения ===")),
                "Бюджет «Еда»: Приближение к лимиту", "Бюджет «Транспорт»: Лимит превышен",
                "Вы вышли из аккаунта.", FINISHED);
        assertFalse(output.contains("Отрицательный баланс:"));
        assertFalse(output.contains("Нулевой баланс:"));
        assertFalse(output.contains(repository.findByUsername("alice").orElseThrow().getPasswordHash()));

        FinancialState state = readState("alice");
        assertEquals(new FinanceSummary(amount("5000"), amount("4700"), amount("300")), state.summary());
        assertEquals(List.of(FOOD, SALARY, TRANSPORT), state.categories().stream().map(CategoryDto::name).toList());
        CategoryDto food = state.category(FOOD);
        CategoryDto transport = state.category(TRANSPORT);
        assertEquals(3, state.history().size());
        assertTransaction(state.history().get(0), state.category(SALARY), INCOME, "5000");
        assertTransaction(state.history().get(1), food, EXPENSE, "3200");
        assertTransaction(state.history().get(2), transport, EXPENSE, "1500");
        assertEquals(List.of(new BudgetSummary(food.id(), FOOD, amount("4000"), amount("3200"), amount("800")),
                new BudgetSummary(transport.id(), TRANSPORT, amount("1000"), amount("1500"), amount("-500"))),
                state.budgets());
        assertEquals(List.of(new BudgetNotification(food.id(), FOOD, amount("4000"), amount("3200"), APPROACHING_LIMIT),
                new BudgetNotification(transport.id(), TRANSPORT, amount("1000"), amount("1500"), LIMIT_EXCEEDED)),
                state.alerts());
    }

    @Test
    void shouldRecoverFromInvalidInputsWithoutCreatingExtraRecords() {
        String output = run("99", "1", "bad name", PASSWORD, PASSWORD,
                "1", "rejected", PASSWORD, "mismatched-only-password", "1", "alice", PASSWORD, PASSWORD,
                "2", "alice", "wrong-only-password", "2", "alice", PASSWORD,
                "5", "2", FOOD, "2", "2", "еда", "2", "0", "2", "9", "1", "0", "-1", "пять", "42,50",
                "7", "2", "2024-12-31", "2024-01-01", "", "", "2", "1", FOOD, "0", "10");

        assertInOrder(output, "Введите целое число от 0 до 3.", "Недопустимое имя пользователя.",
                "Пароли не совпадают.", "Регистрация завершена.", "Неверное имя пользователя или пароль.",
                "Вы вошли в аккаунт.", "Категория с таким названием уже существует.",
                "Введите целое число от 0 до 1.", "Введите положительную сумму", "Расход добавлен.",
                "Начальная дата не может быть позже конечной.", "Финансовый результат выборки: -42.50");
        assertEquals(3, count(output, "Введите положительную сумму"));
        assertEquals(1, count(output, "Регистрация завершена."));
        assertEquals(1, count(output, "Расход добавлен."));
        assertFalse(output.contains("mismatched-only-password"));
        assertFalse(output.contains("wrong-only-password"));
        assertTrue(repository.findByUsername("rejected").isEmpty());
        FinancialState state = readState("alice");
        assertEquals(List.of(FOOD), state.categories().stream().map(CategoryDto::name).toList());
        assertEquals(1, state.history().size());
        assertTransaction(state.history().getFirst(), state.category(FOOD), EXPENSE, "42.50");
        assertEquals(new FinanceSummary(amount("0"), amount("42.50"), amount("-42.50")), state.summary());
        assertTrue(state.budgets().isEmpty());
    }

    @Test
    void shouldUseRenamedCategoryAcrossHistoryBudgetsStatisticsAndAlerts() {
        run("1", "alice", PASSWORD, PASSWORD, "2", "alice", PASSWORD,
                "5", "2", FOOD, "2", "0", "6", "1", "1", "4000", "0", "2", "1", "3200", "10");
        FinancialState before = readState("alice");
        CategoryDto original = before.category(FOOD);

        String output = run("2", "alice", PASSWORD, "5", "3", "1", "Продукты", "0",
                "4", "6", "2", "0", "7", "3", "", "", "2", "1", "Продукты",
                "3", "", "", "2", "1", FOOD, "0", "8", "10");

        assertInOrder(output, "Категория «Еда» переименована в «Продукты».",
                "Расход | Продукты | 3200.00", "Продукты | Лимит: 4000.00 | Потрачено: 3200.00 | Остаток: 800.00",
                "Продукты | Расход | 3200.00", "В выборке нет операций по категориям.", WARNING + "Еда.",
                "Бюджет «Продукты»: Приближение к лимиту");
        FinancialState after = readState("alice");
        assertEquals(List.of(new CategoryDto(original.id(), "Продукты", EXPENSE)), after.categories());
        assertEquals(before.history(), after.history());
        assertTransaction(after.history().getFirst(), original, EXPENSE, "3200");
        assertEquals(before.summary(), after.summary());
        assertEquals(List.of(new BudgetSummary(original.id(), "Продукты", amount("4000"), amount("3200"),
                amount("800"))), after.budgets());
        assertEquals(List.of(new BudgetNotification(original.id(), "Продукты", amount("4000"), amount("3200"),
                APPROACHING_LIMIT), new BalanceNotification(amount("-3200"), NEGATIVE)), after.alerts());
    }

    @Test
    void shouldFilterDatesTypesAndCategoryNamesIncludingCommasAndMissingNames() {
        String output = run("1", "alice", PASSWORD, PASSWORD, "2", "alice", PASSWORD,
                "5", "2", SALARY, "1", "2", FOOD, "2", "2", TRANSPORT, "2",
                "2", "Дом, ремонт", "2", "2", "Здоровье", "2", "0",
                "1", "1", "1000", "2", "2", "100", "2", "4", "200", "2", "1", "300", "3",
                "7", "1", "1900-01-01", "9999-12-31", "2", "1", "Транспорт, Связь, Еда, Путешествия",
                "2", "", "", "2", "2", "Дом, ремонт", "",
                "3", "", "", "2", "1", "Еда, Транспорт",
                "1", "1900-01-01", "1900-01-02", "0", "1", FOOD,
                "3", "", "", "2", "1", "Здоровье",
                "3", "", "", "2", "1", "Путешествия, Связь", "0", "10");

        String[] parts = output.split(Pattern.quote(STATISTICS_MENU), -1);
        assertEquals(8, parts.length);
        assertContains(parts[0], "Баланс: 400.00");
        assertInOrder(parts[1], "Расход | Еда | 100.00", "Расход | Транспорт | 200.00",
                WARNING + "Путешествия, Связь.");
        assertFalse(parts[1].contains("Доход | Зарплата |"));
        assertFalse(parts[1].contains("Расход | Дом, ремонт |"));
        assertContains(parts[2], "Доходы выборки: 0.00", "Расходы выборки: 300.00",
                "Финансовый результат выборки: -300.00");
        assertFalse(parts[2].contains("Баланс:"));
        assertFalse(parts[2].contains(WARNING));
        assertInOrder(parts[3], "Еда | Расход | 100.00", "Транспорт | Расход | 200.00");
        assertFalse(parts[3].contains("Дом, ремонт | Расход |"));
        assertContains(parts[4], "Транзакций нет.");
        assertContains(parts[5], "В выборке нет операций по категориям.");
        assertFalse(parts[4].contains(WARNING));
        assertFalse(parts[5].contains(WARNING));
        assertInOrder(parts[6], "В выборке нет операций по категориям.", WARNING + "Путешествия, Связь.");
        FinancialState state = readState("alice");
        assertEquals(new FinanceSummary(amount("1000"), amount("600"), amount("400")), state.summary());
        assertEquals(4, state.history().size());
        assertTransaction(state.history().getLast(), state.category("Дом, ремонт"), EXPENSE, "300");
        assertEquals(5, state.categories().size());
        assertTrue(state.alerts().isEmpty());
    }

    @Test
    void shouldShowOnlyCurrentAlertsAfterEveryBudgetAndBalanceTransition() {
        String output = run("1", "alice", PASSWORD, PASSWORD, "2", "alice", PASSWORD,
                "5", "2", SALARY, "1", "2", FOOD, "2", "0", "1", "1", "5000",
                "6", "1", "1", "4000", "0", "2", "1", "3199.99", "2", "1", "0.01",
                "2", "1", "800", "2", "1", "1001", "6", "1", "1", "7000", "0",
                "1", "1", "1", "1", "1", "100", "8", "10");

        List<String> screens = Arrays.asList(output.split(Pattern.quote(ACCOUNT_MENU), -1));
        List<String> expenses = screens.stream().filter(screen -> screen.contains("Расход добавлен.")).toList();
        assertEquals(4, expenses.size());
        assertEquals(List.of(), alertLines(expenses.get(0)));
        assertEquals(List.of("Бюджет «Еда»: Приближение к лимиту. Лимит: 4000.00. Потрачено: 3200.00. Остаток: 800.00"),
                alertLines(expenses.get(1)));
        assertEquals(List.of("Бюджет «Еда»: Лимит исчерпан. Лимит: 4000.00. Потрачено: 4000.00. Остаток: 0.00"),
                alertLines(expenses.get(2)));
        assertEquals(List.of("Бюджет «Еда»: Лимит превышен. Лимит: 4000.00. Потрачено: 5001.00. Превышение: 1001.00",
                "Отрицательный баланс: -1.00"), alertLines(expenses.get(3)));
        List<String> limits = screens.stream().filter(screen -> screen.contains("Бюджет сохранён.")).toList();
        assertEquals(2, limits.size());
        assertEquals(List.of(), alertLines(limits.getFirst()));
        assertEquals(List.of("Отрицательный баланс: -1.00"), alertLines(limits.getLast()));
        List<String> income = screens.stream().filter(screen -> screen.contains("Доход добавлен.")).toList();
        assertEquals(3, income.size());
        assertEquals(List.of("Нулевой баланс: 0.00"), alertLines(income.get(1)));
        assertEquals(List.of(), alertLines(income.get(2)));
        assertContains(output, "Активных финансовых оповещений нет.");
        FinancialState state = readState("alice");
        assertEquals(new FinanceSummary(amount("5101"), amount("5001.00"), amount("100.00")), state.summary());
        assertEquals(7, state.history().size());
        assertEquals(List.of(new BudgetSummary(state.category(FOOD).id(), FOOD, amount("7000"),
                amount("5001.00"), amount("1999.00"))), state.budgets());
        assertTrue(state.alerts().isEmpty());
    }

    @Test
    void shouldIsolateAccountsThroughAliceBobAliceSwitchInOneRun() {
        String output = run("1", "alice", PASSWORD, PASSWORD, "1", "bob", PASSWORD, PASSWORD,
                "2", "alice", PASSWORD, "5", "2", FOOD, "2", "0", "6", "1", "1", "4000", "0", "2", "1", "3200",
                "3", "4", "7", "3", "", "", "2", "1", FOOD, "0", "8", "0",
                "2", "bob", PASSWORD, "5", "2", FOOD, "2", "0", "6", "1", "1", "1000", "0", "2", "1", "1500",
                "3", "4", "7", "3", "", "", "2", "1", FOOD, "0", "8", "0",
                "2", "alice", PASSWORD, "3", "4", "7", "3", "", "", "2", "1", FOOD, "0", "8", "0", "0");

        String[] screens = output.split(Pattern.quote("Вы вошли в аккаунт."), -1);
        assertEquals(4, screens.length);
        for (String alice : List.of(screens[1], screens[3])) {
            assertContains(alice, "Общие расходы: 3200.00", "Расход | Еда | 3200.00", "Еда | Расход | 3200.00",
                    "Бюджет «Еда»: Приближение к лимиту", "Отрицательный баланс: -3200.00");
            assertFalse(alice.contains("1500.00"));
        }
        assertContains(screens[2], "Общие расходы: 1500.00", "Расход | Еда | 1500.00",
                "Еда | Расход | 1500.00", "Бюджет «Еда»: Лимит превышен", "Отрицательный баланс: -1500.00");
        assertFalse(screens[2].contains("3200.00"));
        FinancialState alice = readState("alice");
        FinancialState bob = readState("bob");
        assertNotEquals(alice.category(FOOD).id(), bob.category(FOOD).id());
        assertEquals(1, alice.history().size());
        assertEquals(1, bob.history().size());
        assertTransaction(alice.history().getFirst(), alice.category(FOOD), EXPENSE, "3200");
        assertTransaction(bob.history().getFirst(), bob.category(FOOD), EXPENSE, "1500");
        assertEquals(amount("4000"), alice.budgets().getFirst().limit());
        assertEquals(amount("1000"), bob.budgets().getFirst().limit());
        assertEquals(alice, readState("alice"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("incompleteOperations")
    void shouldFinishOnEofWithoutCommittingIncompleteOperation(String scenario, String script, String prompt) {
        prepareAccount();
        FinancialState before = readState("alice");

        String output = run(script);

        assertInOrder(output, prompt, FINISHED);
        assertFalse(output.contains("Введите целое число"));
        assertFalse(output.contains("Доход добавлен."));
        assertFalse(output.contains("Расход добавлен."));
        assertFalse(output.contains("Бюджет сохранён."));
        assertFalse(output.contains("переименована"));
        assertFalse(output.contains("=== Отфильтрованная история транзакций ==="));
        assertTrue(repository.findByUsername("newbie").isEmpty());
        assertEquals(before, readState("alice"));
    }

    private static Stream<Arguments> incompleteOperations() {
        String login = "2\nalice\n" + PASSWORD + "\n";
        return Stream.of(
                Arguments.of("registration", "1\nnewbie\n" + PASSWORD, "Подтвердите пароль:"),
                Arguments.of("login", "2\nalice", "Пароль:"),
                Arguments.of("income", login + "1\n1", "Сумма:"),
                Arguments.of("expense", login + "2\n1", "Сумма:"),
                Arguments.of("new budget", login + "6\n1\n2", "Лимит бюджета:"),
                Arguments.of("existing budget", login + "6\n1\n1", "Лимит бюджета:"),
                Arguments.of("rename", login + "5\n3\n1", "Новое название:"),
                Arguments.of("statistics", login + "7\n1\n2024-01-01", "Конечная дата"));
    }

    @Test
    void shouldKeepAllFinancialDataAfterRepeatedReadsThroughCli() {
        prepareAccount();
        FinancialState before = readState("alice");
        String readCommands = String.join("\n", "3", "4", "5", "1", "0", "6", "2", "3", "1", "0",
                "7", "2", "", "", "0", "1", "", "0", "8", "9");

        String output = run("2", "alice", PASSWORD, readCommands, readCommands, "10");

        for (String title : List.of("=== Финансовая сводка ===", "=== История транзакций ===",
                "=== Финансовая сводка по фильтру ===", "=== Финансовые оповещения ===", "=== Помощь ===")) {
            assertEquals(2, count(output, title), title);
        }
        assertEquals(2, Arrays.stream(output.split(Pattern.quote(ACCOUNT_MENU)))
                .filter(screen -> screen.contains("=== Управление категориями ===")
                        && screen.contains("Еда | Расход") && screen.contains("Зарплата | Доход")).count());
        assertEquals(4, count(output, "Еда | Лимит: 4000.00"));
        assertEquals(before, readState("alice"));
    }

    private void prepareAccount() {
        run("1", "alice", PASSWORD, PASSWORD, "2", "alice", PASSWORD,
                "5", "2", SALARY, "1", "2", FOOD, "2", "2", TRANSPORT, "2", "0",
                "6", "1", "1", "4000", "0", "1", "1", "1000", "2", "1", "3200", "10");
    }

    private String run(String... lines) {
        StringWriter output = new StringWriter();
        ConsoleIO io = new ConsoleIO(new StringReader(String.join("\n", lines)), output);
        new ConsoleApplication(io, auth, session, finance, categories, budgets, statistics, notifications).run();
        String text = output.toString();
        assertFalse(session.isAuthenticated());
        assertEquals(1, count(text, FINISHED));
        assertFalse(text.contains(PASSWORD));
        return text;
    }

    private FinancialState readState(String username) {
        char[] password = PASSWORD.toCharArray();
        try {
            session.start(auth.login(username, password));
            return new FinancialState(finance.getSummary(), categories.getCategories(), finance.getTransactions(),
                    budgets.getBudgetSummaries(), notifications.getNotifications());
        } finally {
            Arrays.fill(password, '\0');
            session.clear();
        }
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
    }

    private static void assertTransaction(Transaction actual, CategoryDto category, TransactionType type, String amount) {
        assertEquals(category.id(), actual.getCategoryId());
        assertEquals(type, actual.getType());
        assertEquals(new BigDecimal(amount), actual.getAmount());
    }

    private static List<String> alertLines(String screen) {
        return screen.lines().filter(line -> line.startsWith("Бюджет «") || line.startsWith("Отрицательный баланс:")
                || line.startsWith("Нулевой баланс:")).toList();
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

    private static int count(String output, String fragment) {
        return output.split(Pattern.quote(fragment), -1).length - 1;
    }

    private record FinancialState(FinanceSummary summary, List<CategoryDto> categories, List<Transaction> history,
                                  List<BudgetSummary> budgets, List<FinancialNotification> alerts) {
        private CategoryDto category(String name) {
            return categories.stream().filter(category -> category.name().equals(name)).findFirst().orElseThrow();
        }
    }
}

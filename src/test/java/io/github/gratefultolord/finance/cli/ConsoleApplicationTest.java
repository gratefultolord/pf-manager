package io.github.gratefultolord.finance.cli;

import java.io.IOError;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleApplicationTest {
    private static final String PASSWORD = "test-only-password";
    private static final String GUEST_MENU = "=== Personal Finance Manager ===";
    private static final String ACCOUNT_MENU = "=== Личный кабинет ===";
    private static final String GOODBYE = "Работа программы завершена.";
    private static final String INVALID_CREDENTIALS = "Неверное имя пользователя или пароль.";

    private final UserRepository repository = new InMemoryUserRepository();
    private final UserSession session = new UserSession();
    private final AuthService authService = new AuthService(repository, new Pbkdf2PasswordHasher());
    private final FinanceService financeService = new FinanceService(session);
    private final CategoryService categoryService = new CategoryService(session);
    private final BudgetService budgetService = new BudgetService(session);
    private final StatisticsService statisticsService = new StatisticsService(session);
    private final NotificationService notificationService = new NotificationService(budgetService, financeService);

    @Test
    void shouldRequireEveryConstructorDependency() {
        ConsoleIO io = new ConsoleIO(new StringReader(""), new StringWriter());
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(null,
                        authService, session, financeService, categoryService, budgetService, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        null, session, financeService, categoryService, budgetService, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, null, financeService, categoryService, budgetService, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, session, null, categoryService, budgetService, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, session, financeService, null, budgetService, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, session, financeService, categoryService, null, statisticsService, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, session, financeService, categoryService, budgetService, null, notificationService)),
                () -> assertThrows(NullPointerException.class, () -> new ConsoleApplication(io,
                        authService, session, financeService, categoryService, budgetService, statisticsService, null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0\n1", ""})
    void shouldShowGuestMenuAndStopOnExitOrEof(String script) {
        String output = run(script);
        assertContains(output, GUEST_MENU, "1. Регистрация", "2. Вход", "3. Помощь",
                "0. Завершить работу", "Выберите действие:", GOODBYE);
        assertEquals(1, count(output, GUEST_MENU));
        assertFalse(output.contains("Имя пользователя:"));
        assertFalse(output.contains("Введите целое число"));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldRetryUnknownGuestCommandAndShowHelp() {
        String output = run("15", "не число", "3", "0");

        assertContains(output, "=== Помощь ===", "учёта личных финансов", "Регистрация", "Вход",
                "Команды 1–8 личного кабинета позволяют добавлять доходы и расходы", "выхода из аккаунта",
                "1250,50", "ГГГГ-ММ-ДД", "категории", "Для выхода из подменю выберите 0",
                "завершения программы", "Данные хранятся только в памяти", GOODBYE);
        assertEquals(2, count(output, "Введите целое число от 0 до 3."));
        assertEquals(4, count(output, "Выберите действие:"));
    }

    @Test
    void shouldRegisterWithoutOpeningSessionOrPrintingSecrets() {
        String output = run("1", "Alice", PASSWORD, PASSWORD, "0");
        User user = repository.findByUsername("alice").orElseThrow();

        assertContains(output, "Регистрация завершена.", GOODBYE);
        assertEquals(2, count(output, GUEST_MENU));
        assertFalse(output.contains(ACCOUNT_MENU));
        assertFalse(output.contains(PASSWORD));
        assertFalse(output.contains(user.getPasswordHash()));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldStopBeforeAcknowledgingRegistrationWhenPersistenceFails() {
        StringWriter output = new StringWriter();
        ConsoleIO io = new ConsoleIO(new StringReader(String.join("\n", "1", "Alice", PASSWORD, PASSWORD,
                "2", "Alice", PASSWORD)), output);
        StorageException failure = new StorageException("test-only persistence error");
        ConsoleApplication application = new ConsoleApplication(io, authService, session, financeService,
                categoryService, budgetService, statisticsService, notificationService, () -> {
                    assertTrue(repository.existsByUsername("alice"));
                    throw failure;
                });

        assertSame(failure, assertThrows(StorageException.class, application::run));
        assertEquals(1, count(output.toString(), GUEST_MENU));
        assertFalse(output.toString().contains("Регистрация завершена."));
        assertFalse(output.toString().contains("Вы вошли в аккаунт."));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldRejectMismatchedPasswordsWithoutCreatingAccount() {
        String output = run("1", "alice", PASSWORD, "different-password", "0");

        assertContains(output, "Пароли не совпадают.", GOODBYE);
        assertTrue(repository.findByUsername("alice").isEmpty());
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldRejectInvalidUsernameAndShortPasswordThenContinueRegistration() {
        String output = run("1", " alice ", PASSWORD, PASSWORD,
                "1", "alice", "short", "short", "1", "alice", PASSWORD, PASSWORD, "0");

        assertContains(output, "Недопустимое имя пользователя.", "Недопустимый пароль.",
                "Регистрация завершена.", GOODBYE);
        assertEquals(1, count(output, "Регистрация завершена."));
        assertFalse(output.contains("уже существует"));
        assertTrue(repository.findByUsername("alice").isPresent());
        assertFalse(session.isAuthenticated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1\nalice", "1\nalice\n" + PASSWORD})
    void shouldStopOnEofAtEachRegistrationPromptWithoutCreatingUser(String script) {
        String output = run(script);

        assertContains(output, GOODBYE);
        assertFalse(output.contains("Регистрация завершена."));
        assertTrue(repository.findByUsername("alice").isEmpty());
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldLoginAfterRegistrationAndExitFromAccountMenu() {
        String output = run("1", "Alice", PASSWORD, PASSWORD, "2", "ALICE", PASSWORD, "10");

        assertContains(output, "Вы вошли в аккаунт.", ACCOUNT_MENU, "Пользователь: alice", "Баланс: 0.00", GOODBYE);
        assertEquals(2, count(output, GUEST_MENU));
        assertFalse(session.isAuthenticated());
        assertTrue(repository.findByUsername("alice").isPresent());
    }

    @Test
    void shouldGiveSameMessageForWrongPasswordAndUnknownUserThenRetryLogin() {
        register("alice");
        String output = run("2", "alice", "wrong-password", "2", "unknown", PASSWORD,
                "2", " alice ", PASSWORD, "2", "alice", PASSWORD, "10");

        assertEquals(3, count(output, INVALID_CREDENTIALS));
        assertEquals(1, count(output, ACCOUNT_MENU));
        assertContains(output, "Вы вошли в аккаунт.", GOODBYE);
        assertTrue(repository.findByUsername("unknown").isEmpty());
        assertFalse(session.isAuthenticated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "2\nalice"})
    void shouldStopOnEofWhileReadingCredentials(String script) {
        register("alice");
        String output = run(script);

        assertContains(output, GOODBYE);
        assertFalse(output.contains(ACCOUNT_MENU));
        assertFalse(output.contains(INVALID_CREDENTIALS));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldRunEveryFinancialCommandAndReturnFromSubmenus() {
        User alice = register("alice");
        addIncome(alice, "500.125");
        String output = run("2", "alice", PASSWORD, "11",
                "1", "1", "200", "5", "2", "Еда", "2", "0", "2", "1", "100",
                "3", "4", "6", "1", "1", "100", "2", "3", "1", "0",
                "7", "1", "", "", "0", "1", "", "0", "8", "9", "10");

        assertContains(output, "Пользователь: alice", "Баланс: 500.125", "1. Добавить доход", "2. Добавить расход",
                "3. Финансовая сводка", "4. История транзакций", "5. Управление категориями",
                "6. Управление бюджетами", "7. Статистика", "8. Финансовые оповещения",
                "9. Помощь", "0. Выйти из аккаунта", "10. Завершить работу", "=== Помощь ===", GOODBYE);
        assertContains(output, "Доход добавлен.", "Расход добавлен.", "Категория «Еда» создана.",
                "=== Финансовая сводка ===", "Общие доходы: 700.125", "Общие расходы: 100.00",
                "=== История транзакций ===", "Бюджет сохранён.", "Лимит исчерпан",
                "=== Отфильтрованная история транзакций ===", "=== Финансовые оповещения ===");
        assertFalse(output.contains("Команда будет доступна после реализации финансового меню."));
        assertEquals(1, count(output, "Введите целое число от 0 до 10."));
        assertFalse(session.isAuthenticated());
        session.start(alice);
        try {
            assertEquals(3, financeService.getTransactions().size());
            assertEquals(new BigDecimal("600.125"), financeService.getSummary().balance());
            assertEquals(new BigDecimal("100"), budgetService.findBudgetSummary("Еда").orElseThrow().limit());
        } finally {
            session.clear();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"6", "1\n1"})
    void shouldClearSessionOnEofInsideFinancialCommand(String command) {
        User alice = register("alice");
        Transaction income = addIncome(alice, "500.125");

        String output = run("2", "alice", PASSWORD, command);

        assertContains(output, ACCOUNT_MENU, GOODBYE);
        assertFalse(output.contains("Доход добавлен."));
        assertFalse(session.isAuthenticated());
        session.start(alice);
        try {
            assertEquals(List.of(income), financeService.getTransactions());
            assertTrue(budgetService.getBudgetSummaries().isEmpty());
        } finally {
            session.clear();
        }
    }

    @Test
    void shouldLogoutAndSwitchBetweenAccountsWithIndependentBalances() {
        addIncome(register("alice"), "120.50");
        addIncome(register("bob"), "300");
        String output = run("2", "alice", PASSWORD, "0", "2", "bob", PASSWORD, "0",
                "2", "alice", PASSWORD, "10");

        List<String> accountDetails = output.lines()
                .filter(line -> line.startsWith("Пользователь: ") || line.startsWith("Баланс: "))
                .toList();
        assertEquals(List.of("Пользователь: alice", "Баланс: 120.50", "Пользователь: bob",
                "Баланс: 300.00", "Пользователь: alice", "Баланс: 120.50"), accountDetails);
        assertEquals(2, count(output, "Вы вышли из аккаунта."));
        assertEquals(3, count(output, GUEST_MENU));
        assertContains(output, GOODBYE);
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldClearActiveSessionOnEofInAccountMenu() {
        register("alice");
        String output = run("2", "alice", PASSWORD);

        assertContains(output, ACCOUNT_MENU, GOODBYE);
        assertEquals(1, count(output, ACCOUNT_MENU));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldPreserveAccountAfterDuplicateRegistrationAndFailedLogin() {
        User alice = register("alice");
        Transaction income = addIncome(alice, "125.00");
        String hash = alice.getPasswordHash();
        String output = run("1", "ALICE", "different-password", "different-password",
                "2", "alice", "wrong-password", "2", "alice", PASSWORD, "10");

        assertContains(output, "Пользователь с таким именем уже существует.", INVALID_CREDENTIALS,
                "Баланс: 125.00", GOODBYE);
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
        assertEquals(hash, alice.getPasswordHash());
        assertFalse(output.contains(hash));
        assertFalse(output.contains("different-password"));
        assertFalse(output.contains("wrong-password"));
        assertFalse(session.isAuthenticated());
        session.start(alice);
        try {
            assertEquals(List.of(income), financeService.getTransactions());
            assertEquals(new FinanceSummary(new BigDecimal("125.00"), BigDecimal.ZERO, new BigDecimal("125.00")),
                    financeService.getSummary());
        } finally {
            session.clear();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldPropagateReadFailureAndClearActiveSession(boolean nativeConsoleFailure) {
        register("alice");
        IOException cause = new IOException("read failed");
        IOError nativeFailure = new IOError(cause);
        StringReader reader = new StringReader("2\nalice\n" + PASSWORD + "\n") {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                int count = super.read(buffer, offset, length);
                if (count != -1) {
                    return count;
                }
                if (nativeConsoleFailure) {
                    throw nativeFailure;
                }
                throw cause;
            }
        };
        StringWriter output = new StringWriter();
        ConsoleApplication application = application(new ConsoleIO(reader, output));

        if (nativeConsoleFailure) {
            assertSame(nativeFailure, assertThrows(IOError.class, application::run));
        } else {
            assertSame(cause, assertThrows(UncheckedIOException.class, application::run).getCause());
        }
        assertContains(output.toString(), ACCOUNT_MENU);
        assertFalse(output.toString().contains(GOODBYE));
        assertFalse(output.toString().contains("Введите целое число"));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldPropagateWriteFailureAndClearActiveSession() {
        session.start(register("alice"));
        IOException failure = new IOException("write failed");
        Writer writer = new Writer() {
            @Override
            public void write(char[] buffer, int offset, int length) throws IOException {
                throw failure;
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        ConsoleApplication application = application(new ConsoleIO(new StringReader("10"), writer));

        assertSame(failure, assertThrows(UncheckedIOException.class, application::run).getCause());
        assertFalse(session.isAuthenticated());
    }

    private String run(String... lines) {
        StringWriter output = new StringWriter();
        application(new ConsoleIO(new StringReader(String.join("\n", lines)), output)).run();
        return output.toString();
    }

    private ConsoleApplication application(ConsoleIO io) {
        return new ConsoleApplication(io, authService, session, financeService,
                categoryService, budgetService, statisticsService, notificationService);
    }

    private User register(String username) {
        char[] password = PASSWORD.toCharArray();
        try {
            return authService.register(username, password);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private Transaction addIncome(User user, String amount) {
        session.start(user);
        try {
            categoryService.createCategory("Зарплата", INCOME);
            return financeService.addIncome(new BigDecimal(amount), "Зарплата");
        } finally {
            session.clear();
        }
    }

    private static int count(String output, String fragment) {
        return output.split(Pattern.quote(fragment), -1).length - 1;
    }

    private static void assertContains(String output, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(output.contains(fragment), () -> "Expected output to contain: " + fragment);
        }
    }
}

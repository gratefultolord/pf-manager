package io.github.gratefultolord.finance.cli;

import java.util.Arrays;
import java.util.Objects;

import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.exception.AuthenticationException;
import io.github.gratefultolord.finance.core.model.User;

public final class ConsoleApplication {
    private static final String ACTION_PROMPT = "Выберите действие: ";
    private static final String USERNAME_PROMPT = "Имя пользователя: ";
    private static final String PASSWORD_PROMPT = "Пароль: ";
    private static final String USERNAME_FORMAT_ERROR = "username must contain ";

    private final ConsoleIO io;
    private final ConsoleInput input;
    private final AuthService authService;
    private final UserSession session;
    private final FinanceService financeService;

    public ConsoleApplication(ConsoleIO io, AuthService authService, UserSession session, FinanceService financeService,
                              CategoryService categoryService, BudgetService budgetService,
                              StatisticsService statisticsService, NotificationService notificationService) {
        this.io = Objects.requireNonNull(io, "io must not be null");
        this.authService = Objects.requireNonNull(authService, "authService must not be null");
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.financeService = Objects.requireNonNull(financeService, "financeService must not be null");
        Objects.requireNonNull(categoryService, "categoryService must not be null");
        Objects.requireNonNull(budgetService, "budgetService must not be null");
        Objects.requireNonNull(statisticsService, "statisticsService must not be null");
        Objects.requireNonNull(notificationService, "notificationService must not be null");
        this.input = new ConsoleInput(io);
    }

    public void run() {
        try {
            boolean running = true;
            while (running) {
                running = session.isAuthenticated() ? handleAccountMenu() : handleGuestMenu();
            }
        } catch (EndOfInputException ignored) {
            // EOF и явная команда завершения приводят к одному результату.
        } finally {
            session.clear();
        }
        io.println("Работа программы завершена.");
    }

    private boolean handleGuestMenu() {
        io.print("""
                === Personal Finance Manager ===

                1. Регистрация
                2. Вход
                3. Помощь
                0. Завершить работу

                """);
        switch (input.readInt(ACTION_PROMPT, 0, 3)) {
            case 0 -> { return false; }
            case 1 -> register();
            case 2 -> login();
            case 3 -> showHelp();
        }
        return true;
    }

    private boolean handleAccountMenu() {
        String username = session.requireCurrentUser().getUsername();
        String balance = ConsoleFormatter.formatAmount(financeService.getSummary().balance());
        io.print("""
                === Личный кабинет ===

                Пользователь: %s
                Баланс: %s

                1. Добавить доход
                2. Добавить расход
                3. Финансовая сводка
                4. История транзакций
                5. Управление категориями
                6. Управление бюджетами
                7. Статистика
                8. Финансовые оповещения
                9. Помощь
                0. Выйти из аккаунта
                10. Завершить работу

                """.formatted(username, balance));
        switch (input.readInt(ACTION_PROMPT, 0, 10)) {
            case 0 -> {
                session.clear();
                io.println("Вы вышли из аккаунта.");
            }
            case 1, 2, 3, 4, 5, 6, 7, 8 -> io.println("Команда будет доступна после реализации финансового меню.");
            case 9 -> showHelp();
            case 10 -> { return false; }
        }
        return true;
    }

    private void register() {
        String username = io.readLine(USERNAME_PROMPT);
        char[] password = io.readPassword(PASSWORD_PROMPT);
        char[] confirmation = null;
        try {
            confirmation = io.readPassword("Подтвердите пароль: ");
            if (!Arrays.equals(password, confirmation)) {
                io.println("Пароли не совпадают.");
                return;
            }
            try {
                authService.register(username, password);
            } catch (IllegalArgumentException error) {
                io.println(registrationError(error));
                return;
            }
            io.println("Регистрация завершена. Войдите в аккаунт через главное меню.");
        } finally {
            Arrays.fill(password, '\0');
            if (confirmation != null) {
                Arrays.fill(confirmation, '\0');
            }
        }
    }

    private String registrationError(IllegalArgumentException error) {
        String message = Objects.toString(error.getMessage(), "");
        if (message.startsWith(USERNAME_FORMAT_ERROR)) {
            return "Недопустимое имя пользователя.";
        }
        if (message.startsWith("password length must be between ")) {
            return "Недопустимый пароль. Проверьте его длину.";
        }
        if (message.startsWith("username already exists: ")) {
            return "Пользователь с таким именем уже существует.";
        }
        throw error;
    }

    private void login() {
        String username = io.readLine(USERNAME_PROMPT);
        char[] password = io.readPassword(PASSWORD_PROMPT);
        User user;
        try {
            user = authService.login(username, password);
        } catch (AuthenticationException | IllegalArgumentException error) {
            if (error instanceof IllegalArgumentException
                    && !Objects.toString(error.getMessage(), "").startsWith(USERNAME_FORMAT_ERROR)) {
                throw error;
            }
            io.println("Неверное имя пользователя или пароль.");
            return;
        } finally {
            Arrays.fill(password, '\0');
        }
        session.start(user);
        io.println("Вы вошли в аккаунт.");
    }

    private void showHelp() {
        io.print("""
                === Помощь ===

                Personal Finance Manager предназначен для учёта личных финансов.
                Сначала выберите «Регистрация», задайте имя и подтвердите пароль.
                Затем выберите «Вход» и введите имя пользователя и пароль.

                Команды 1–8 личного кабинета пока недоступны. Они предназначены для
                учёта доходов и расходов, просмотра сводки и истории, управления
                категориями и бюджетами, просмотра статистики и оповещений.

                Для выхода из аккаунта выберите 0 в личном кабинете.
                Для завершения программы выберите 10 в личном кабинете или 0 в главном меню.
                Данные хранятся только в памяти и не сохраняются после завершения процесса.

                """);
    }
}

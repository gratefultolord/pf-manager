package io.github.gratefultolord.finance.cli;

import java.util.Arrays;
import java.util.Objects;

import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.DataExchangeService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.service.TransferService;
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
    private final FinancialCommands financialCommands;
    private final StatePersistence persistence;
    private final DataExchangeCommands exchangeCommands;
    private final TransferCommands transferCommands;

    public ConsoleApplication(ConsoleIO io, AuthService authService, UserSession session, FinanceService financeService,
                              CategoryService categoryService, BudgetService budgetService,
                              StatisticsService statisticsService, NotificationService notificationService) {
        this(io, authService, session, financeService, categoryService, budgetService, statisticsService,
                notificationService, StatePersistence.NONE);
    }

    public ConsoleApplication(ConsoleIO io, AuthService authService, UserSession session, FinanceService financeService,
                              CategoryService categoryService, BudgetService budgetService, StatisticsService statisticsService,
                              NotificationService notificationService, StatePersistence persistence) {
        this(io, authService, session, financeService, categoryService, budgetService, statisticsService,
                notificationService, persistence, null);
    }

    public ConsoleApplication(ConsoleIO io, AuthService authService, UserSession session, FinanceService financeService,
                              CategoryService categoryService, BudgetService budgetService, StatisticsService statisticsService,
                              NotificationService notificationService, StatePersistence persistence,
                              DataExchangeService exchange) {
        this(io, authService, session, financeService, categoryService, budgetService, statisticsService,
                notificationService, persistence, exchange, null);
    }

    public ConsoleApplication(ConsoleIO io, AuthService authService, UserSession session, FinanceService financeService,
                              CategoryService categoryService, BudgetService budgetService, StatisticsService statisticsService,
                              NotificationService notificationService, StatePersistence persistence,
                              DataExchangeService exchange, TransferService transfers) {
        this.io = Objects.requireNonNull(io, "io must not be null");
        this.authService = Objects.requireNonNull(authService, "authService must not be null");
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.financeService = Objects.requireNonNull(financeService, "financeService must not be null");
        this.persistence = Objects.requireNonNull(persistence, "persistence must not be null");
        this.financialCommands = new FinancialCommands(io, financeService, categoryService, budgetService,
                statisticsService, notificationService, persistence);
        this.input = new ConsoleInput(io);
        this.exchangeCommands = exchange == null ? null : new DataExchangeCommands(io, input, exchange,
                categoryService, persistence, financialCommands::showNotifications);
        this.transferCommands = transfers == null ? null : new TransferCommands(io, input, transfers,
                persistence, financialCommands::showNotifications);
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
            case 0 -> {
                return false;
            }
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
                %s%s
                """.formatted(username, balance,
                exchangeCommands == null ? "" : "11. Импорт и экспорт данных\n",
                transferCommands == null ? "" : "12. Перевести средства другому пользователю\n"));
        int lastCommand = transferCommands != null ? 12 : (exchangeCommands != null ? 11 : 10);
        switch (input.readInt(ACTION_PROMPT, 0, lastCommand)) {
            case 0 -> {
                session.clear();
                io.println("Вы вышли из аккаунта.");
            }
            case 1 -> financialCommands.addIncome();
            case 2 -> financialCommands.addExpense();
            case 3 -> financialCommands.showFinanceSummary();
            case 4 -> financialCommands.showTransactionHistory();
            case 5 -> financialCommands.manageCategories();
            case 6 -> financialCommands.manageBudgets();
            case 7 -> financialCommands.showStatistics();
            case 8 -> financialCommands.showNotifications();
            case 9 -> showHelp();
            case 10 -> {
                return false;
            }
            case 11 -> {
                if (exchangeCommands == null) {
                    io.println("Команда недоступна.");
                } else {
                    exchangeCommands.run();
                }
            }
            case 12 -> transferCommands.run();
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
            persistence.save();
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

                Команды 1–8 личного кабинета позволяют добавлять доходы и расходы,
                смотреть сводку и историю, управлять категориями и бюджетами,
                получать статистику и финансовые оповещения.
                Суммы вводите целыми или дробными с точкой или запятой, например 1250,50.
                В статистике можно задать включительный период в формате ГГГГ-ММ-ДД,
                тип операции и категории. Enter оставляет дату без ограничения.
                Названия с запятой вводите в режиме по одному названию на строку.
                Для выхода из подменю выберите 0 («Назад»).

                Для выхода из аккаунта выберите 0 в личном кабинете.
                Для завершения программы выберите 10 в личном кабинете или 0 в главном меню.
                """);
        if (exchangeCommands != null) {
            io.print("""
                    Команда 11 экспортирует кошелёк в JSON или CSV и выгружает статистику в TXT.
                    Импорт заменяет данные текущего кошелька только после подтверждения.
                    Экспортируемые файлы не зашифрованы.
                    """);
        }
        if (transferCommands != null) {
            io.print("""
                    Команда 12 переводит средства зарегистрированному пользователю по имени.
                    Проверьте получателя и сумму перед подтверждением. Перевод выполняется без комиссии.
                    """);
        }
        if (persistence == StatePersistence.NONE) {
            io.println("Данные хранятся только в памяти и не сохраняются после завершения процесса.");
        } else {
            io.print("""
                    Изменения автоматически сохраняются в ./data или в директории,
                    заданной при запуске через --data-dir <путь>. Файлы не зашифрованы.
                    Режим --recover-previous проверяет и восстанавливает предыдущий снимок при исправном CURRENT.
                    Изменения более нового поколения после восстановления могут быть потеряны.
                    """);
        }
        io.println();
    }
}

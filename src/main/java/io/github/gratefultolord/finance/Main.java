package io.github.gratefultolord.finance;

import java.io.IOError;
import java.io.UncheckedIOException;

import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.cli.ConsoleApplication;
import io.github.gratefultolord.finance.cli.ConsoleIO;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        ConsoleIO io = ConsoleIO.system();
        UserRepository repository = new InMemoryUserRepository();
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        UserSession session = new UserSession();
        AuthService authService = new AuthService(repository, passwordHasher);
        FinanceService financeService = new FinanceService(session);
        CategoryService categoryService = new CategoryService(session);
        BudgetService budgetService = new BudgetService(session);
        StatisticsService statisticsService = new StatisticsService(session);
        NotificationService notificationService = new NotificationService(budgetService, financeService);
        ConsoleApplication application = new ConsoleApplication(io, authService, session, financeService,
                categoryService, budgetService, statisticsService, notificationService);

        try {
            application.run();
        } catch (UncheckedIOException | IOError error) {
            System.err.println("Ошибка ввода-вывода консоли. Работа программы завершена.");
            System.exit(1);
        }
    }
}

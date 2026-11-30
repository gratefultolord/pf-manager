package io.github.gratefultolord.finance;

import java.io.IOError;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.DataExchangeService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.service.TransferService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.cli.ConsoleApplication;
import io.github.gratefultolord.finance.cli.ConsoleIO;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.exchange.FileDataExchange;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.storage.JsonSnapshotStorage;
import io.github.gratefultolord.finance.infrastructure.storage.JsonWalletStorage;
import io.github.gratefultolord.finance.infrastructure.storage.StorageLock;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Options options;
        try {
            options = Options.parse(args);
        } catch (IllegalArgumentException error) {
            System.err.println("Ошибка аргументов. Использование: java -jar pf-manager.jar "
                    + "[--data-dir <путь>] [--recover-previous]");
            System.exit(1);
            return;
        }

        try (StorageLock lock = StorageLock.acquire(options.directory())) {
            JsonSnapshotStorage storage = JsonSnapshotStorage.withPasswordHashValidation(
                    options.directory(), Pbkdf2PasswordHasher::validateEncoding);
            if (options.recoverPrevious()) {
                storage.recoverPrevious();
                System.out.println("Предыдущий снимок восстановлен. Изменения более нового поколения могут быть потеряны.");
                return;
            }
            runConsole(storage, options.directory());
        } catch (StorageException error) {
            System.err.println("Программа остановлена из-за ошибки хранения. " + error.getMessage());
            System.exit(1);
        } catch (UncheckedIOException | IOError error) {
            System.err.println("Ошибка ввода-вывода консоли. Работа программы завершена.");
            System.exit(1);
        }
    }

    private static void runConsole(JsonSnapshotStorage storage, Path dataDirectory) {
        UserRepository repository = new InMemoryUserRepository();
        storage.loadAll().forEach(repository::save);
        ConsoleIO io = ConsoleIO.system();
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        UserSession session = new UserSession();
        AuthService authService = new AuthService(repository, passwordHasher);
        WalletStorageValidator walletValidator = JsonWalletStorage::validateStorable;
        FinanceService financeService = new FinanceService(session, walletValidator);
        CategoryService categoryService = new CategoryService(session, walletValidator);
        BudgetService budgetService = new BudgetService(session, walletValidator);
        StatisticsService statisticsService = new StatisticsService(session);
        NotificationService notificationService = new NotificationService(budgetService, financeService);
        DataExchangeService exchange = new DataExchangeService(session, new FileDataExchange(dataDirectory),
                statisticsService, financeService, budgetService, notificationService);
        TransferService transfers = new TransferService(session, repository, walletValidator);
        ConsoleApplication application = new ConsoleApplication(io, authService, session, financeService,
                categoryService, budgetService, statisticsService, notificationService,
                () -> storage.saveAll(repository.findAll()), exchange, transfers);

        application.run();
    }

    private record Options(Path directory, boolean recoverPrevious) {
        private static Options parse(String[] args) {
            Path directory = null;
            boolean recoverPrevious = false;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--data-dir" -> {
                        if (directory != null || i + 1 == args.length
                                || args[i + 1].isBlank() || args[i + 1].startsWith("--")) {
                            throw new IllegalArgumentException("Invalid --data-dir");
                        }
                        directory = Path.of(args[++i]);
                    }
                    case "--recover-previous" -> {
                        if (recoverPrevious) {
                            throw new IllegalArgumentException("Duplicate --recover-previous");
                        }
                        recoverPrevious = true;
                    }
                    default -> throw new IllegalArgumentException("Unknown option");
                }
            }
            return new Options(directory == null ? Path.of("data") : directory, recoverPrevious);
        }
    }
}

package io.github.gratefultolord.finance.cli;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format;
import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.DataExchangeService;
import io.github.gratefultolord.finance.application.service.DataExchangeService.PreparedImport;

import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatAmount;

final class DataExchangeCommands {
    private final ConsoleIO io;
    private final ConsoleInput input;
    private final TransactionFilterReader filterReader;
    private final DataExchangeService exchange;
    private final CategoryService categories;
    private final StatePersistence persistence;
    private final Runnable showNotifications;

    DataExchangeCommands(ConsoleIO io, ConsoleInput input, DataExchangeService exchange, CategoryService categories,
                         StatePersistence persistence, Runnable showNotifications) {
        this.io = io;
        this.input = input;
        this.filterReader = new TransactionFilterReader(io, input);
        this.exchange = exchange;
        this.categories = categories;
        this.persistence = persistence;
        this.showNotifications = showNotifications;
    }

    void run() {
        while (true) {
            io.print("""
                    === Импорт и экспорт данных ===

                    1. Экспорт кошелька в JSON
                    2. Экспорт кошелька в CSV
                    3. Импорт кошелька из JSON
                    4. Импорт кошелька из CSV
                    5. Выгрузить финансовую статистику в файл
                    0. Назад

                    """);
            switch (input.readInt("Выберите действие: ", 0, 5)) {
                case 0 -> {
                    return;
                }
                case 1 -> exportWallet(Format.JSON);
                case 2 -> exportWallet(Format.CSV);
                case 3 -> importWallet(Format.JSON);
                case 4 -> importWallet(Format.CSV);
                case 5 -> exportReport();
            }
        }
    }

    private void exportWallet(Format format) {
        export((file, replace) -> exchange.exportWallet(file, format, replace));
    }

    private void exportReport() {
        var filter = filterReader.read(categories.getCategories());
        export((file, replace) -> exchange.exportReport(file, filter, replace));
    }

    private void export(Export operation) {
        try {
            Path file = readPath("Путь к файлу назначения: ");
            boolean exists = exchange.outputExists(file);
            if (exists && !input.readConfirmation("Файл существует. Перезаписать? [да/нет]: ")) {
                io.println("Экспорт отменён.");
                return;
            }
            operation.write(file, exists);
        } catch (DataExchangeException error) {
            io.println(error.getMessage());
            return;
        }
        io.println("Файл экспортирован.");
    }

    private void importWallet(Format format) {
        PreparedImport prepared;
        try {
            prepared = exchange.prepareImport(readPath("Путь к файлу импорта: "), format);
        } catch (DataExchangeException error) {
            io.println(error.getMessage());
            return;
        }

        var preview = prepared.preview();
        var totals = preview.totals();
        io.println("Категорий: %d | Транзакций: %d | Бюджетов: %d"
                .formatted(preview.categories(), preview.transactions(), preview.budgets()));
        io.println("Доходы: %s | Расходы: %s | Баланс: %s".formatted(
                formatAmount(totals.totalIncome()), formatAmount(totals.totalExpenses()), formatAmount(totals.balance())));
        io.println("Импорт полностью заменит финансовые данные текущего кошелька.");
        if (!input.readConfirmation("Подтвердить импорт? [да/нет]: ")) {
            io.println("Импорт отменён.");
            return;
        }

        exchange.applyImport(prepared);
        persistence.save();
        io.println("Кошелёк импортирован.");
        showNotifications.run();
    }

    private Path readPath(String prompt) {
        try {
            return Path.of(input.readNonBlank(prompt));
        } catch (InvalidPathException error) {
            throw new DataExchangeException("Некорректный путь к файлу.");
        }
    }

    @FunctionalInterface
    private interface Export {
        void write(Path file, boolean replace);
    }
}

package io.github.gratefultolord.finance.integration;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format;
import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.DataExchangeService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.cli.ConsoleApplication;
import io.github.gratefultolord.finance.cli.ConsoleIO;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.infrastructure.exchange.FileDataExchange;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.storage.JsonSnapshotStorage;
import io.github.gratefultolord.finance.infrastructure.storage.StorageLock;

import static io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format.CSV;
import static io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataExchangeIntegrationTest {
    private static final String PASSWORD = "test-only-data-exchange";
    private static final String IMPORTED = "Кошелёк импортирован.";
    private static final String[] SETUP = {
            "1", "Alice", PASSWORD, PASSWORD, "2", "Alice", PASSWORD,
            "5", "2", "Зарплата", "1", "2", "Продукты", "2", "2", "Транспорт", "2",
            "2", "Здоровье", "2", "0",
            "1", "1", "5000.00", "2", "2", "3200.125", "2", "3", "1500.00",
            "6", "1", "2", "4000", "1", "3", "1000", "1", "1", "500", "0",
            "0", "1", "Bob", PASSWORD, PASSWORD, "2", "Bob", PASSWORD,
            "1", "да", "Зарплата", "1", "77.00", "10"
    };

    @TempDir
    Path root;

    @ParameterizedTest
    @EnumSource(Format.class)
    void shouldExportAndRestoreAfterRestartWithoutChangingCredentialsOrBob(Format format) throws IOException {
        Path json = root.resolve("wallet.json");
        Path csv = root.resolve("wallet.csv");
        Path txt = root.resolve("report.txt");
        UUID aliceId;
        UUID walletId;
        String hash;
        List<UUID> history;
        UUID health;
        try (Runtime first = new Runtime()) {
            first.cli(SETUP);
            var alice = first.user("alice");
            aliceId = alice.getId();
            walletId = alice.getWallet().getId();
            hash = alice.getPasswordHash();
            history = ids(alice);
            health = alice.getWallet().findCategoryByName("Здоровье").orElseThrow().getId();
            String pointerBefore = pointer();
            int saves = first.saves.get();

            String exports = first.cli("2", "alice", PASSWORD, "9", "11", "1", json.toString(), "2", csv.toString(),
                    "5", "2020-01-01", "2099-12-31", "2", "1", "Продукты, Нет категории", txt.toString(), "0", "10");
            assertTrue(exports.contains("11. Импорт и экспорт данных"));
            assertTrue(exports.contains("Импорт заменяет данные текущего кошелька только после подтверждения."));
            assertEquals(3L, exports.lines().filter(line -> line.contains("Файл экспортирован.")).count());
            assertEquals(pointerBefore, pointer());
            assertEquals(saves, first.saves.get());
            assertEquals(history, ids(alice));
            assertFalse(Files.readString(json).contains(hash));
            assertFalse(Files.readString(csv).contains(hash));
            assertFalse(Files.readString(txt).contains(hash));
            assertFalse(Files.readString(json).contains(aliceId.toString()));
            assertFalse(Files.readString(csv).contains(first.user("bob").getWallet().getId().toString()));

            String report = Files.readString(txt);
            for (String line : List.of("Начало периода: 2020-01-01", "Конец периода: 2099-12-31", "Тип операции: Расход",
                    "Расходы выборки: 3200.125", "Финансовый результат выборки: -3200.125",
                    "Предупреждение: категории не найдены: «Нет категории»",
                    "Общий баланс: 299.875", "Остаток: 799.875", "Остаток: -500.00",
                    "Лимит превышен", "Приближение к лимиту")) {
                assertTrue(report.contains(line), () -> "Expected report text: " + line);
            }
            assertFalse(report.contains("alice"));
            assertFalse(report.contains("bob"));

            first.cli("2", "alice", PASSWORD, "2", "2", "17.00", "10");
            assertEquals(new BigDecimal("282.875"), alice.getWallet().getBalance());
            Path file = format == JSON ? json : csv;
            int beforeImport = first.saves.get();
            StringWriter output = new StringWriter();
            first.cli(output, () -> {
                assertFalse(output.toString().contains(IMPORTED));
                assertEquals(new BigDecimal("299.875"), alice.getWallet().getBalance());
                first.save();
            }, "2", "alice", PASSWORD, "11", importCommand(format), file.toString(), "да", "0", "10");
            assertEquals(beforeImport + 1, first.saves.get());
            assertTrue(output.toString().contains("Категорий: 4 | Транзакций: 3 | Бюджетов: 3"));
            assertTrue(output.toString().contains(IMPORTED));
            assertTrue(output.toString().contains("Бюджет «Транспорт»: Лимит превышен"));
            assertEquals(history, ids(alice));
        }
        try (Runtime restarted = new Runtime()) {
            assertFalse(restarted.session.isAuthenticated());
            String output = restarted.cli("2", "alice", PASSWORD, "3", "10");
            assertTrue(output.contains("Вы вошли в аккаунт."));
            assertTrue(output.contains("Общие доходы: 5000.00"));
            assertTrue(output.contains("Общие расходы: 4700.125"));
            User alice = restarted.user("alice");
            assertEquals(aliceId, alice.getId());
            assertEquals(walletId, alice.getWallet().getId());
            assertTrue(hash.equals(alice.getPasswordHash()));
            assertEquals(history, ids(alice));
            assertEquals(new BigDecimal("299.875"), alice.getWallet().getBalance());
            assertEquals(new BigDecimal("500"), alice.getWallet().getRemainingBudget(health));
            assertEquals(new BigDecimal("77.00"), restarted.user("bob").getWallet().getBalance());

            Path file = format == JSON ? json : csv;
            restarted.cli("2", "alice", PASSWORD, "11", importCommand(format), file.toString(), "да", "0", "10");
            assertEquals(history, ids(alice));
        }
    }

    @Test
    void shouldKeepWalletAndCurrentWhenImportIsDeclinedBrokenOrInterrupted() throws IOException {
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            Path file = root.resolve("valid.json");
            StringWriter exports = new StringWriter();
            application.cli(exports, application::save, "2", "bob", PASSWORD, "11", "1", file.toString(), "0", "10");
            Path corrupt = Files.writeString(root.resolve("corrupt.json"), "{bad");
            String pointerBefore = pointer();
            int saves = application.saves.get();
            var alice = application.user("alice");
            var before = ids(alice);

            String output = application.cli("2", "alice", PASSWORD, "11", "3", file.toString(), "нет",
                    "3", corrupt.toString(), "3", root.resolve("missing.json").toString(), "0", "3", "10");
            assertTrue(output.contains("Импорт отменён."));
            assertTrue(output.contains("invalid JSON"));
            assertTrue(output.contains("Файл импорта не найден."));
            assertTrue(output.contains("Общие доходы: 5000.00"));
            assertFalse(output.contains(IMPORTED));

            output = application.cli("2", "alice", PASSWORD, "11", "3", file.toString());
            assertTrue(output.contains("Подтвердить импорт?"));
            assertFalse(output.contains(IMPORTED));
            assertFalse(application.session.isAuthenticated());
            assertEquals(before, ids(alice));
            assertEquals(saves, application.saves.get());
            assertEquals(pointerBefore, pointer());
        }
    }

    @Test
    void shouldPromptForOverwriteAndProtectPermanentStorage() throws IOException {
        Path file = Files.writeString(root.resolve("existing.csv"), "old");
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            String current = pointer();
            int saves = application.saves.get();
            String output = application.cli("2", "alice", PASSWORD, "11", "2", file.toString(), "нет",
                    "1", data().resolve("CURRENT").toString(), "0", "10");
            assertTrue(output.contains("Файл существует. Перезаписать?"));
            assertTrue(output.contains("Экспорт отменён."));
            assertTrue(output.contains("Запись во внутреннее хранилище запрещена."));
            assertEquals("old", Files.readString(file));

            output = application.cli("2", "alice", PASSWORD, "11", "2", file.toString(), "да", "0", "10");
            assertTrue(output.contains("Файл экспортирован."));
            assertEquals(3, application.files.readWallet(file, CSV).getTransactions().size());
            assertEquals(current, pointer());
            assertEquals(saves, application.saves.get());
        }
    }

    @Test
    void shouldFailStopAfterImportWhenPublicationFailsAndReopenOldGeneration() throws IOException {
        String old;
        Path file = root.resolve("bob.csv");
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            application.cli("2", "bob", PASSWORD, "11", "2", file.toString(), "0", "10");
            old = pointer();
            AtomicInteger calls = new AtomicInteger();
            StringWriter output = new StringWriter();
            assertThrows(StorageException.class, () -> application.cli(output, () -> {
                calls.incrementAndGet();
                assertEquals(new BigDecimal("77.00"), application.user("alice").getWallet().getBalance());
                throw new StorageException("controlled publication failure");
            }, "2", "alice", PASSWORD, "11", "4", file.toString(), "да", "0", "3", "10"));

            assertEquals(1, calls.get());
            assertFalse(output.toString().contains(IMPORTED));
            assertFalse(output.toString().contains("Общие доходы:"));
            assertFalse(application.session.isAuthenticated());
            assertEquals(old, pointer());
        }
        try (Runtime restarted = new Runtime()) {
            assertEquals(new BigDecimal("299.875"), restarted.user("alice").getWallet().getBalance());
            assertEquals(new BigDecimal("77.00"), restarted.user("bob").getWallet().getBalance());
        }
    }

    @Test
    void shouldRequireSessionKeepImportBoundToItsOwnerAndSupportAnEmptyReplacement() {
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            Path empty = root.resolve("empty.json");
            application.files.writeWallet(empty, JSON, Wallet.create(), false);
            var service = application.exchange;
            assertThrows(IllegalStateException.class, () -> service.prepareImport(empty, JSON));
            assertThrows(IllegalStateException.class, () -> service.exportWallet(empty, JSON, true));
            assertThrows(IllegalStateException.class, () -> service.exportReport(root.resolve("report"), TransactionFilter.all(), false));
            assertThrows(IllegalStateException.class, () -> service.outputExists(empty));

            var alice = application.user("alice");
            application.session.start(alice);
            var prepared = service.prepareImport(empty, JSON);
            assertEquals(0, prepared.preview().transactions());
            assertEquals(3, alice.getWallet().getTransactions().size());
            var wallet = alice.getWallet();
            application.session.clear();
            application.session.start(application.user("bob"));
            assertThrows(IllegalStateException.class, () -> service.applyImport(prepared));
            assertEquals(new BigDecimal("77.00"), application.user("bob").getWallet().getBalance());
            application.session.clear();
            application.session.start(alice);
            service.applyImport(prepared);
            assertSame(wallet, alice.getWallet());
            assertTrue(alice.getWallet().getTransactions().isEmpty());
            assertTrue(alice.getWallet().getCategories().isEmpty());
            assertTrue(alice.getWallet().getBudgets().isEmpty());
        }
    }

    @Test
    void shouldRejectCsvThatPassesDomainButExceedsStorageLimitsBeforeConfirmation() throws IOException {
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            Path file = root.resolve("wallet.csv");
            application.cli("2", "alice", PASSWORD, "11", "2", file.toString(), "0", "10");
            Files.writeString(file, Files.readString(file).replace("3200.125", "1E+10001"));
            String before = pointer();
            var alice = application.user("alice");
            application.session.start(alice);
            DataExchangeException error = assertThrows(DataExchangeException.class,
                    () -> application.exchange.prepareImport(file, CSV));
            assertTrue(error.getMessage().contains("кошелёк нельзя сохранить"));
            assertEquals(new BigDecimal("299.875"), alice.getWallet().getBalance());
            assertEquals(before, pointer());
        }
    }

    @Test
    void shouldCopyAnotherAccountsFinancialDataWithoutChangingEitherAccountIdentity() throws IOException {
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            Path file = root.resolve("bob.csv");
            User bob = application.user("bob");
            User alice = application.user("alice");
            var aliceWallet = alice.getWallet();
            List<UUID> bobHistory = ids(bob);
            String current = pointer();
            application.cli("2", "bob", PASSWORD, "11", "2", file.toString(), "0", "10");
            assertEquals(current, pointer());
            assertTrue(application.cli("2", "alice", PASSWORD, "11", "4", file.toString(), "да", "0", "10")
                    .contains(IMPORTED));
            assertSame(aliceWallet, alice.getWallet());
            assertNotEquals(aliceWallet.getId(), bob.getWallet().getId());
            assertEquals(bobHistory, ids(alice));
            assertEquals(new BigDecimal("77.00"), aliceWallet.getBalance());
            assertEquals(bobHistory, ids(bob));
            assertEquals(new BigDecimal("77.00"), bob.getWallet().getBalance());
        }
    }

    @Test
    void shouldRejectSmallCsvWhenItsPermanentJsonExceedsDocumentLimit() throws IOException {
        try (Runtime application = new Runtime()) {
            application.cli(SETUP);
            User alice = application.user("alice");
            Path file = root.resolve("large-state.csv");
            StringBuilder csv = new StringBuilder("schemaVersion,recordType,id,categoryId,name,type,amount,limit,createdAt\n");
            csv.append("1,WALLET,").append(UUID.randomUUID()).append(",,,,,,\n");
            String largeName = "\0".repeat(800_000);
            for (int i = 0; i < 4; i++) {
                csv.append("1,CATEGORY,").append(UUID.randomUUID()).append(",,")
                        .append("Категория ").append(i).append(largeName).append(",EXPENSE,,,\n");
            }
            Files.writeString(file, csv);
            String before = pointer();
            application.session.start(alice);

            DataExchangeException error = assertThrows(DataExchangeException.class,
                    () -> application.exchange.prepareImport(file, CSV));
            assertTrue(error.getMessage().contains("document exceeds"));
            assertEquals(new BigDecimal("299.875"), alice.getWallet().getBalance());
            assertEquals(before, pointer());
        }
    }

    private Path data() {
        return root.resolve("data");
    }

    private String pointer() throws IOException {
        return Files.readString(data().resolve("CURRENT"));
    }

    private static String importCommand(Format format) {
        return format == JSON ? "3" : "4";
    }

    private static List<UUID> ids(User user) {
        return user.getWallet().getTransactions().stream().map(Transaction::getId).toList();
    }

    private final class Runtime implements AutoCloseable {
        private final StorageLock lock = StorageLock.acquire(data());
        private final JsonSnapshotStorage storage = new JsonSnapshotStorage(data());
        private final InMemoryUserRepository repository = new InMemoryUserRepository();
        private final UserSession session = new UserSession();
        private final AuthService auth = new AuthService(repository, new Pbkdf2PasswordHasher());
        private final FinanceService finance = new FinanceService(session);
        private final BudgetService budgets = new BudgetService(session);
        private final CategoryService categories = new CategoryService(session);
        private final NotificationService notifications = new NotificationService(budgets, finance);
        private final StatisticsService statistics = new StatisticsService(session);
        private final FileDataExchange files = new FileDataExchange(data());
        private final DataExchangeService exchange = new DataExchangeService(session, files, statistics,
                finance, budgets, notifications);
        private final AtomicInteger saves = new AtomicInteger();

        private Runtime() {
            storage.loadAll().forEach(repository::save);
        }

        private User user(String username) {
            return repository.findByUsername(username).orElseThrow();
        }

        private String cli(String... lines) {
            var output = new StringWriter();
            cli(output, this::save, lines);
            return output.toString();
        }

        private void cli(StringWriter output, StatePersistence persistence, String... lines) {
            var io = new ConsoleIO(new StringReader(String.join("\n", lines)), output);
            new ConsoleApplication(io, auth, session, finance, categories, budgets, statistics,
                    notifications, persistence, exchange).run();
        }

        private void save() {
            storage.saveAll(repository.findAll());
            saves.incrementAndGet();
        }

        @Override
        public void close() {
            session.clear();
            lock.close();
        }
    }
}

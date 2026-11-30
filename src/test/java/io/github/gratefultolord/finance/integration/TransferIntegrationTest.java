package io.github.gratefultolord.finance.integration;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format;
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
import io.github.gratefultolord.finance.infrastructure.storage.JsonWalletStorage;
import io.github.gratefultolord.finance.infrastructure.storage.StorageLock;
import io.github.gratefultolord.finance.infrastructure.storage.TransferSnapshotFault;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferIntegrationTest {
    private static final String PASSWORD = "transfer-test-only-password";
    private static final String OUTGOING = "Исходящие переводы";
    private static final String INCOMING = "Входящие переводы";
    private static final String SUCCESS = "Перевод выполнен.";

    @TempDir
    Path root;

    @Test
    void shouldSaveBothLegsBeforeAcknowledgingAndRestoreThemAfterRestart() throws IOException {
        User alice;
        User bob;
        Transaction outgoing;
        Transaction incoming;
        try (Runtime application = startWithBalances()) {
            alice = application.user("alice");
            bob = application.user("bob");
            String oldPointer = pointer();
            var output = new StringWriter();
            application.cli(output, () -> {
                assertFalse(output.toString().contains(SUCCESS));
                assertSame(alice, application.session.requireCurrentUser());
                assertEquals(amount("3499.875"), alice.getWallet().getBalance());
                assertEquals(amount("2500.125"), bob.getWallet().getBalance());
                application.save();
            }, "2", "alice", PASSWORD, "9", "12", "BOB", "1500.125", "да", "10");
            assertEquals(2, application.saves.get());
            assertNotEquals(oldPointer, pointer());
            assertTrue(output.toString().contains("12. Перевести средства другому пользователю"));
            assertTrue(output.toString().contains("Команда 12 переводит средства"));
            assertTrue(output.toString().contains("Сумма перевода: 1500.125"));
            assertTrue(output.toString().contains(SUCCESS));
            assertTrue(output.toString().contains("Ваш баланс: 3499.875"));
            assertFalse(output.toString().contains("2500.125"));
            assertFalse(output.toString().contains(PASSWORD));
            assertFalse(output.toString().contains(alice.getPasswordHash()));
            assertFalse(output.toString().contains(bob.getPasswordHash()));
            assertFalse(application.session.isAuthenticated());
            outgoing = alice.getWallet().getTransactions().getLast();
            incoming = bob.getWallet().getTransactions().getLast();
            assertNotEquals(outgoing.getId(), incoming.getId());
            assertEquals(outgoing.getCreatedAt(), incoming.getCreatedAt());
        }
        try (Runtime restarted = new Runtime()) {
            assertFalse(restarted.session.isAuthenticated());
            User restoredAlice = restarted.user("alice");
            User restoredBob = restarted.user("bob");
            assertIdentity(alice, restoredAlice);
            assertIdentity(bob, restoredBob);
            assertEquals(amount("5000"), restoredAlice.getWallet().getTotalIncome());
            assertEquals(amount("1500.125"), restoredAlice.getWallet().getTotalExpenses());
            assertEquals(amount("2500.125"), restoredBob.getWallet().getTotalIncome());
            assertEquals(amount("0"), restoredBob.getWallet().getTotalExpenses());
            assertEquals(0, amount("6000").compareTo(restoredAlice.getWallet().getBalance().add(restoredBob.getWallet().getBalance())));
            assertLeg(outgoing, restoredAlice.getWallet().getTransactions().getLast());
            assertLeg(incoming, restoredBob.getWallet().getTransactions().getLast());
            String output = restarted.cli("2", "alice", PASSWORD, "4", "0", "2", "bob", PASSWORD, "4", "10");
            assertTrue(output.contains("Расход | Исходящие переводы | 1500.125"));
            assertTrue(output.contains("Доход | Входящие переводы | 1500.125"));
            assertFalse(restarted.session.isAuthenticated());
            assertEquals(0, restarted.saves.get());
        }
    }

    @Test
    void shouldTransferFullBalanceShowZeroAlertAndRejectFurtherTransfer() throws IOException {
        try (Runtime application = startWithBalances()) {
            String output = application.cli("2", "alice", PASSWORD, "12", "bob", "ноль", "0", "5000", "да",
                    "12", "bob", "1", "да", "10");
            assertTrue(output.contains("Введите положительную сумму"));
            assertTrue(output.contains(SUCCESS));
            assertTrue(output.contains("Ваш баланс: 0.00"));
            assertTrue(output.contains("Нулевой баланс: 0.00"));
            assertTrue(output.contains("Недостаточно средств для перевода."));
            assertEquals(amount("0"), application.user("alice").getWallet().getBalance());
            assertEquals(amount("6000"), application.user("bob").getWallet().getBalance());
            assertEquals(2, application.saves.get());
        }
    }

    @Test
    void shouldContinueAfterRejectionsAndKeepBothWalletsAndPointerUnchanged() throws IOException {
        try (Runtime application = startWithBalances()) {
            String original = pointer();
            Path exported = root.resolve("state.json");
            String sender = state(application, "alice", exported);
            String recipient = state(application, "bob", exported);
            String oversizedScale = "1." + "0".repeat(10_001);
            String output = application.cli("2", "alice", PASSWORD, "12", "bob", "5001", "да",
                    "12", "ALICE", "1", "да", "12", "ghost", "1", "да", "12", "bad name", "1", "да",
                    "12", "bob", oversizedScale, "да", "3", "10");
            assertTrue(output.contains("Недостаточно средств для перевода."));
            assertTrue(output.contains("Перевод самому себе запрещён."));
            assertTrue(output.contains("Получатель не найден."));
            assertTrue(output.contains("Некорректное имя получателя."));
            assertTrue(output.contains("Перевод превышает ограничения формата хранения."));
            assertTrue(output.contains("Общие доходы: 5000.00"));
            assertFalse(output.contains(SUCCESS));
            assertEquals(original, pointer());
            assertEquals(sender, state(application, "alice", exported));
            assertEquals(recipient, state(application, "bob", exported));
            assertEquals(1, application.saves.get());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"12", "12\nbob", "12\nbob\n20", "12\nbob\n20\nнет\n10"})
    void shouldLeaveBalancesUntouchedOnEofOrDeclinedConfirmation(String input) throws IOException {
        try (Runtime application = startWithBalances()) {
            String original = pointer();
            String output = application.cli("2", "alice", PASSWORD, input);
            assertFalse(output.contains(SUCCESS));
            if (input.contains("нет")) {
                assertTrue(output.contains("Перевод отменён."));
            }
            assertTrue(output.contains("Работа программы завершена."));
            assertFalse(application.session.isAuthenticated());
            assertEquals(original, pointer());
            assertEquals(1, application.saves.get());
            assertOriginalWallets(application);
        }
    }

    @Test
    void shouldFailStopAfterFirstWalletWriteAndKeepOriginalPublishedSnapshot() throws IOException {
        String original;
        AtomicInteger failures = new AtomicInteger();
        try (Runtime application = startWithBalances()) {
            original = pointer();
            Wallet sender = application.user("alice").getWallet();
            Wallet recipient = application.user("bob").getWallet();
            JsonSnapshotStorage interrupted = TransferSnapshotFault.afterFirstWallet(data(), sender.getId(), recipient.getId(),
                    stored -> {
                        assertEquals(amount("3499.875"), stored.getBalance());
                        assertEquals(amount("2500.125"), recipient.getBalance());
                        failures.incrementAndGet();
                    });
            var output = new StringWriter();

            var failure = assertThrows(StorageException.class, () -> application.cli(output,
                    () -> interrupted.saveAll(application.repository.findAll()),
                    "2", "alice", PASSWORD, "12", "bob", "1500.125", "да", "3", "10"));

            assertEquals("controlled failure after the first wallet", failure.getMessage());
            assertFalse(output.toString().contains(SUCCESS));
            assertFalse(output.toString().contains("Общие доходы:"));
            assertFalse(application.session.isAuthenticated());
            assertEquals(original, pointer());
            assertEquals(1, failures.get());
        }
        try (Runtime restarted = new Runtime()) {
            assertOriginalWallets(restarted);
            assertEquals(original, pointer());
        }
    }

    @Test
    void shouldIncludeTransferInHistoryStatisticsBudgetsAndNotifications() {
        try (Runtime application = startWithBalances()) {
            application.cli("2", "alice", PASSWORD, "12", "bob", "1500.125", "да", "10");
            application.session.start(application.user("alice"));
            try {
                application.budgets.setBudget(OUTGOING, amount("1600"));
                var outgoing = new TransactionFilter(null, null, EXPENSE, Set.of(OUTGOING));
                assertEquals(amount("1500.125"), application.statistics.getSummary(outgoing).totalExpenses());
                assertEquals(application.finance.getTransactions().getLast(), application.statistics.getTransactions(outgoing).getFirst());
                assertEquals(OUTGOING, application.statistics.getCategoryStatistics(outgoing).getFirst().categoryName());
                assertEquals(amount("1500.125"), application.budgets.findBudgetSummary(OUTGOING).orElseThrow().spent());
                assertEquals(amount("80"), application.budgets.findBudgetSummary("Счета").orElseThrow().remaining());
                assertEquals("APPROACHING_LIMIT", application.notifications.getBudgetNotifications().getFirst().status().name());
            } finally {
                application.session.clear();
            }
            application.session.start(application.user("bob"));
            try {
                var income = new TransactionFilter(null, null, INCOME, Set.of(INCOMING));
                assertEquals(amount("1500.125"), application.statistics.getSummary(income).totalIncome());
                assertEquals(application.finance.getTransactions().getLast(), application.statistics.getTransactions(income).getFirst());
                assertEquals(INCOMING, application.statistics.getCategoryStatistics(income).getFirst().categoryName());
            } finally {
                application.session.clear();
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void shouldRoundTripTransferWithoutExportingRecipientDataOrCreatingAnotherLeg(Format format) throws IOException {
        try (Runtime application = startWithBalances()) {
            application.cli("2", "alice", PASSWORD, "12", "bob", "1500.125", "да", "10");
            User alice = application.user("alice");
            User bob = application.user("bob");
            var recipientBefore = bob.getWallet().getTransactions();
            var output = root.resolve("wallet." + format.name().toLowerCase(java.util.Locale.ROOT));
            application.session.start(alice);
            try {
                application.exchange.exportWallet(output, format, false);
                String contents = Files.readString(output);
                assertTrue(contents.contains(OUTGOING));
                assertTrue(contents.contains(alice.getWallet().getId().toString()));
                assertFalse(contents.contains(INCOMING));
                assertFalse(contents.contains(bob.getId().toString()));
                assertFalse(contents.contains(bob.getWallet().getId().toString()));
                assertFalse(contents.contains(bob.getPasswordHash()));
                assertFalse(contents.contains("bob"));
                Transaction original = alice.getWallet().getTransactions().getLast();
                var prepared = application.exchange.prepareImport(output, format);
                application.exchange.applyImport(prepared);
                assertEquals(2, alice.getWallet().getTransactions().size());
                assertEquals(amount("3499.875"), alice.getWallet().getBalance());
                assertLeg(original, alice.getWallet().getTransactions().getLast());
                assertEquals(OUTGOING, alice.getWallet().findCategoryById(original.getCategoryId()).orElseThrow().getName());
                assertEquals(recipientBefore, bob.getWallet().getTransactions());
                assertEquals(amount("2500.125"), bob.getWallet().getBalance());
            } finally {
                application.session.clear();
            }
        }
    }

    private Runtime startWithBalances() {
        Runtime application = new Runtime();
        for (String username : List.of("alice", "bob")) {
            User user = application.register(username);
            application.session.start(user);
            application.categories.createCategory("Зарплата", INCOME);
            application.categories.createCategory("Счета", EXPENSE);
            application.finance.addIncome(amount(username.equals("alice") ? "5000" : "1000"), "Зарплата");
            application.budgets.setBudget("Счета", amount("80"));
            application.session.clear();
        }
        application.save();
        return application;
    }

    private static void assertOriginalWallets(Runtime application) {
        assertEquals(amount("5000"), application.user("alice").getWallet().getBalance());
        assertEquals(amount("1000"), application.user("bob").getWallet().getBalance());
        for (String username : List.of("alice", "bob")) {
            var wallet = application.user(username).getWallet();
            assertEquals(1, wallet.getTransactions().size());
            assertEquals(2, wallet.getCategories().size());
            assertEquals(amount("80"), wallet.getRemainingBudget(wallet.findCategoryByName("Счета").orElseThrow().getId()));
            assertTrue(wallet.findCategoryByName(OUTGOING).isEmpty());
            assertTrue(wallet.findCategoryByName(INCOMING).isEmpty());
        }
    }

    private static String state(Runtime application, String username, Path path) throws IOException {
        application.session.start(application.user(username));
        try {
            application.exchange.exportWallet(path, Format.JSON, true);
            return Files.readString(path);
        } finally {
            application.session.clear();
        }
    }

    private static void assertIdentity(User before, User after) {
        assertEquals(before.getId(), after.getId());
        assertEquals(before.getWallet().getId(), after.getWallet().getId());
        assertTrue(before.getPasswordHash().equals(after.getPasswordHash()));
    }

    private static void assertLeg(Transaction before, Transaction after) {
        assertEquals(before.getId(), after.getId());
        assertEquals(before.getAmount(), after.getAmount());
        assertEquals(before.getCategoryId(), after.getCategoryId());
        assertEquals(before.getType(), after.getType());
        assertEquals(before.getCreatedAt(), after.getCreatedAt());
    }

    private Path data() {
        return root.resolve("data");
    }

    private String pointer() throws IOException {
        return Files.readString(data().resolve("CURRENT"));
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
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
        private final DataExchangeService exchange = new DataExchangeService(session, new FileDataExchange(data()),
                statistics, finance, budgets, notifications);
        private final TransferService transfers = new TransferService(session, repository, JsonWalletStorage::validateStorable);
        private final AtomicInteger saves = new AtomicInteger();

        private Runtime() {
            storage.loadAll().forEach(repository::save);
        }

        private User register(String username) {
            char[] password = PASSWORD.toCharArray();
            try {
                return auth.register(username, password);
            } finally {
                Arrays.fill(password, '\0');
            }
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
                    notifications, persistence, exchange, transfers).run();
        }

        private void save() {
            storage.saveAll(repository.findAll());
            saves.incrementAndGet();
        }

        @Override
        public void close() {
            lock.close();
        }
    }
}

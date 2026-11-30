package io.github.gratefultolord.finance.integration;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.cli.ConsoleApplication;
import io.github.gratefultolord.finance.cli.ConsoleIO;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.storage.JsonSnapshotStorage;
import io.github.gratefultolord.finance.infrastructure.storage.JsonWalletStorage;
import io.github.gratefultolord.finance.infrastructure.storage.StorageLock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistenceIntegrationTest {
    private static final String PASSWORD = "persistence-integration-test-only";
    private static final String[] ALICE_SETUP = {
            "1", "Alice", PASSWORD, PASSWORD, "2", "Alice", PASSWORD,
            "5", "2", "Зарплата", "1", "2", "Еда", "2", "2", "Транспорт", "2", "0",
            "1", "1", "5000.00", "2", "1", "3200.125", "2", "2", "1500.00",
            "6", "1", "1", "4000", "1", "2", "1000", "0"
    };
    private static final String[] READ_ONLY = {
            "3", "4", "5", "1", "0", "6", "2", "0", "7", "3", "", "", "2", "1", "", "0", "8", "9"
    };

    @TempDir
    Path directory;

    @Test
    void shouldRestoreAllStateAfterRestartAndPersistSubsequentChanges() throws IOException {
        User initial;
        try (Runtime first = new Runtime(directory)) {
            first.run(join(ALICE_SETUP, "10"));
            initial = first.user("alice");
            assertEquals(9, generationCount());
            assertFalse(first.session.isAuthenticated());
        }
        byte[] pointer = Files.readAllBytes(directory.resolve("CURRENT"));
        try (Runtime second = new Runtime(directory)) {
            assertFalse(second.session.isAuthenticated());
            String output = second.run(join(join(new String[]{"2", "alice", PASSWORD}, READ_ONLY), "10"));

            assertContains(output, "Вы вошли в аккаунт.", "Общие доходы: 5000.00", "Общие расходы: 4700.125",
                    "Баланс: 299.875", "Расход | Еда | 3200.125", "Еда | Расход | 3200.125",
                    "Лимит: 4000.00", "Лимит: 1000.00", "Бюджет «Еда»: Приближение к лимиту",
                    "Бюджет «Транспорт»: Лимит превышен", "Изменения автоматически сохраняются");
            assertFalse(output.contains("Отрицательный баланс"));
            assertFalse(output.contains(PASSWORD));
            assertFalse(output.contains(initial.getPasswordHash()));
            assertFalse(output.contains("Данные хранятся только в памяти"));
            assertArrayEquals(pointer, Files.readAllBytes(directory.resolve("CURRENT")));
            User restored = second.user("alice");
            assertSameState(initial, restored);
            assertEquals(List.of(amount("5000.00"), amount("3200.125"), amount("1500.00")),
                    restored.getWallet().getTransactions().stream().map(Transaction::getAmount).toList());
            assertEquals(new FinanceSummary(amount("5000.00"), amount("4700.125"), amount("299.875")),
                    second.summary("alice"));

            second.run("2", "alice", PASSWORD, "5", "3", "1", "Продукты", "0", "2", "1", "200.00",
                    "6", "1", "1", "5000", "0", "10");
            assertEquals(12, generationCount());
        }
        try (Runtime third = new Runtime(directory)) {
            User restored = third.user("alice");
            assertSameIdentity(initial, restored);
            assertEquals(initial.getWallet().getCategories().keySet(), restored.getWallet().getCategories().keySet());
            assertEquals(transactionIds(initial), transactionIds(restored).subList(0, 3));
            assertEquals(new FinanceSummary(amount("5000.00"), amount("4900.125"), amount("99.875")),
                    third.summary("alice"));
            String output = third.run("2", "alice", PASSWORD, "4", "6", "2", "0", "10");
            assertContains(output, "Расход | Продукты | 3200.125", "Расход | Продукты | 200.00",
                    "Продукты | Лимит: 5000.00");
        }
    }

    @Test
    void shouldKeepBobUnchangedWhenAnAuthenticatedAliceSaves() {
        User bob;
        try (Runtime first = new Runtime(directory)) {
            first.run(join(ALICE_SETUP, "0", "1", "Bob", PASSWORD, PASSWORD, "2", "Bob", PASSWORD,
                    "5", "2", "Еда", "2", "0", "2", "1", "60.00", "6", "1", "1", "100", "0", "10"));
            bob = first.user("bob");
        }
        try (Runtime second = new Runtime(directory)) {
            second.run("2", "alice", PASSWORD, "2", "1", "200.00", "10");
        }
        try (Runtime third = new Runtime(directory)) {
            assertSameState(bob, third.user("bob"));
            assertNotEquals(third.user("alice").getWallet().getId(), third.user("bob").getWallet().getId());
            assertEquals(amount("99.875"), third.summary("alice").balance());
            assertEquals(amount("-60.00"), third.summary("bob").balance());
        }
    }

    @Test
    void shouldPersistExplicitCategoryBeforeAnIncompleteTransactionAndLeaveSessionEmpty() throws IOException {
        try (Runtime first = new Runtime(directory)) {
            String output = first.run("1", "alice", PASSWORD, PASSWORD, "2", "alice", PASSWORD,
                    "2", "да", "Еда", "1");
            assertContains(output, "Категория «Еда» создана.", "Работа программы завершена.");
            assertFalse(output.contains("Расход добавлен."));
            assertFalse(first.session.isAuthenticated());
            assertEquals(2, generationCount());
        }
        try (Runtime second = new Runtime(directory)) {
            assertFalse(second.session.isAuthenticated());
            User alice = second.user("alice");
            assertEquals(List.of("Еда"), alice.getWallet().getCategories().values().stream()
                    .map(category -> category.getName()).toList());
            assertTrue(alice.getWallet().getTransactions().isEmpty());
            assertContains(second.run("2", "alice", PASSWORD, "10"), "Вы вошли в аккаунт.");
        }
    }

    @Test
    void shouldSaveOncePerMutationBeforeAcknowledgingAndSkipFailedOrReadOnlyCommands() throws IOException {
        try (Runtime application = new Runtime(directory)) {
            List<String> acknowledgements = List.of("Регистрация завершена.", "Категория «Зарплата» создана.",
                    "Категория «Еда» создана.", "Доход добавлен.", "Расход добавлен.", "Бюджет сохранён.",
                    "Категория «Еда» переименована в «Продукты».", "Бюджет сохранён.");
            List<Integer> observed = new ArrayList<>();
            StringWriter output = new StringWriter();
            StatePersistence persistence = () -> {
                int index = observed.size();
                String message = acknowledgements.get(index);
                int priorOccurrences = (int) acknowledgements.subList(0, index).stream().filter(message::equals).count();
                assertEquals(priorOccurrences, output.toString().lines().filter(line -> line.contains(message)).count());
                observed.add(index);
                application.save();
            };
            application.run(output, persistence,
                    "1", "bad name", PASSWORD, PASSWORD,
                    "1", "alice", PASSWORD, PASSWORD,
                    "2", "alice", "wrong-test-password", "2", "alice", PASSWORD,
                    "5", "2", "Зарплата", "1", "2", "Еда", "2", "2", "еда", "2", "0",
                    "1", "0", "1", "1", "20.00", "2", "1", "3.00", "6", "1", "1", "5", "0",
                    "5", "3", "1", "Продукты", "0", "6", "1", "1", "10", "0",
                    "3", "4", "8", "9", "0", "3", "0");
            assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), observed);
            assertEquals(8, generationCount());
            assertContains(output.toString(), "Неверное имя пользователя или пароль.", "Файлы не зашифрованы");
        }
    }

    @Test
    void shouldStopImmediatelyOnSaveFailureAndReloadLastPublishedState() throws IOException {
        byte[] pointer;
        try (Runtime first = new Runtime(directory)) {
            first.run(join(ALICE_SETUP, "10"));
        }
        pointer = Files.readAllBytes(directory.resolve("CURRENT"));
        try (Runtime failing = new Runtime(directory)) {
            List<Integer> attempts = new ArrayList<>();
            StringWriter output = new StringWriter();
            StatePersistence fault = () -> {
                attempts.add(failing.user("alice").getWallet().getTransactions().size());
                throw new StorageException("controlled save failure");
            };
            StorageException error = assertThrows(StorageException.class, () -> failing.run(output, fault,
                    "2", "alice", PASSWORD, "2", "1", "100", "3", "10"));
            assertEquals("controlled save failure", error.getMessage());
            assertEquals(List.of(4), attempts);
            assertFalse(output.toString().contains("Расход добавлен."));
            assertFalse(output.toString().contains("=== Финансовая сводка ==="));
            assertFalse(failing.session.isAuthenticated());
        }
        try (Runtime restarted = new Runtime(directory)) {
            assertEquals(3, restarted.user("alice").getWallet().getTransactions().size());
            assertEquals(amount("299.875"), restarted.summary("alice").balance());
            assertArrayEquals(pointer, Files.readAllBytes(directory.resolve("CURRENT")));
        }
    }

    @Test
    void shouldRejectCorruptedStorageWithoutReplacingSavedFilesAndReleaseLock() throws IOException {
        try (Runtime first = new Runtime(directory)) {
            first.run(join(ALICE_SETUP, "10"));
        }
        Path pointer = directory.resolve("CURRENT");
        String corrupt = "{\"schemaVersion\":1,";
        Files.writeString(pointer, corrupt);
        assertThrows(StorageException.class, () -> new Runtime(directory));
        assertEquals(corrupt, Files.readString(pointer));
        assertEquals(9, generationCount());
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertTrue(Files.isRegularFile(pointer));
        }
    }

    private long generationCount() throws IOException {
        try (var generations = Files.list(directory.resolve("generations"))) {
            return generations.count();
        }
    }

    @Test
    void shouldRejectUnsavableChangesBeforeMutationAndPersistNextValidAmount() throws IOException {
        Path pointer = directory.resolve("CURRENT");
        try (Runtime application = new Runtime(directory)) {
            application.run(join(ALICE_SETUP, "10"));
            User alice = application.user("alice");
            byte[] published = Files.readAllBytes(pointer);
            String tooManyDigits = "1".repeat(10_001);
            String tooLongName = "x".repeat(1_048_577);

            String output = application.run("2", "alice", PASSWORD,
                    "1", "1", "0." + "0".repeat(10_000) + "1",
                    "2", "1", tooManyDigits,
                    "6", "1", "1", tooManyDigits, "0",
                    "5", "2", tooLongName, "2", "3", "1", tooLongName, "0", "3", "10");

            assertEquals(5, output.lines().filter(line -> line.contains("Изменение превышает ограничения формата хранения.")).count());
            assertContains(output, "Общие расходы: 4700.125", "Работа программы завершена.");
            assertArrayEquals(published, Files.readAllBytes(pointer));
            assertEquals(9, generationCount());
            assertEquals(3, alice.getWallet().getTransactions().size());
            assertEquals(3, alice.getWallet().getCategories().size());
            var food = alice.getWallet().findCategoryByName("Еда").orElseThrow().getId();
            assertEquals(new BigDecimal("4000"), alice.getWallet().findBudgetByCategoryId(food).orElseThrow().getLimit());

            application.run("2", "alice", PASSWORD, "1", "1", "0.00000000000000000001", "10");
            assertEquals(10, generationCount());
        }
        try (Runtime restarted = new Runtime(directory)) {
            assertEquals(new BigDecimal("0.00000000000000000001"),
                    restarted.user("alice").getWallet().getTransactions().getLast().getAmount());
            assertEquals(new BigDecimal("299.87500000000000000001"), restarted.summary("alice").balance());
        }
    }

    private static void assertSameState(User previous, User restored) {
        assertSameIdentity(previous, restored);
        assertEquals(previous.getWallet().getTransactionTotals(), restored.getWallet().getTransactionTotals());
        assertEquals(transactionIds(previous), transactionIds(restored));
        assertEquals(previous.getWallet().getCategories().keySet(), restored.getWallet().getCategories().keySet());
        assertEquals(previous.getWallet().getBudgets().keySet(), restored.getWallet().getBudgets().keySet());
    }

    private static void assertSameIdentity(User previous, User restored) {
        assertEquals(previous.getId(), restored.getId());
        assertEquals(previous.getWallet().getId(), restored.getWallet().getId());
        assertTrue(previous.getPasswordHash().equals(restored.getPasswordHash()));
    }

    private static List<UUID> transactionIds(User user) {
        return user.getWallet().getTransactions().stream().map(Transaction::getId).toList();
    }

    private static void assertContains(String output, String... fragments) {
        for (String fragment : fragments) {
            assertTrue(output.contains(fragment), () -> "Missing: " + fragment);
        }
    }

    private static String[] join(String[] first, String... rest) {
        String[] result = Arrays.copyOf(first, first.length + rest.length);
        System.arraycopy(rest, 0, result, first.length, rest.length);
        return result;
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
    }

    private static final class Runtime implements AutoCloseable {
        private final StorageLock lock;
        private final JsonSnapshotStorage storage;
        private final InMemoryUserRepository repository = new InMemoryUserRepository();
        private final AuthService auth = new AuthService(repository, new Pbkdf2PasswordHasher());
        private final UserSession session = new UserSession();
        private final FinanceService finance = new FinanceService(session, JsonWalletStorage::validateStorable);
        private final CategoryService categories = new CategoryService(session, JsonWalletStorage::validateStorable);
        private final BudgetService budgets = new BudgetService(session, JsonWalletStorage::validateStorable);
        private final StatisticsService statistics = new StatisticsService(session);
        private final NotificationService notifications = new NotificationService(budgets, finance);

        private Runtime(Path directory) {
            lock = StorageLock.acquire(directory);
            storage = new JsonSnapshotStorage(directory);
            try {
                storage.loadAll().forEach(repository::save);
            } catch (StorageException error) {
                lock.close();
                throw error;
            }
        }

        private String run(String... lines) {
            StringWriter output = new StringWriter();
            run(output, this::save, lines);
            return output.toString();
        }

        private void run(StringWriter output, StatePersistence persistence, String... lines) {
            ConsoleIO io = new ConsoleIO(new StringReader(String.join("\n", lines) + "\n"), output);
            new ConsoleApplication(io, auth, session, finance, categories, budgets, statistics, notifications, persistence).run();
        }

        private void save() {
            storage.saveAll(repository.findAll());
        }

        private User user(String username) {
            return repository.findByUsername(username).orElseThrow();
        }

        private FinanceSummary summary(String username) {
            session.start(user(username));
            try {
                return finance.getSummary();
            } finally {
                session.clear();
            }
        }

        @Override
        public void close() {
            lock.close();
        }
    }
}

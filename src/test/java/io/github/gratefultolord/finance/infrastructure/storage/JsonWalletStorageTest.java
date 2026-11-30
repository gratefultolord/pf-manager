package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.UserAccount;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonWalletStorageTest {
    private static final UUID WALLET_ID = id(1);
    private static final UUID FOOD_ID = id(2);
    private static final UUID SALARY_ID = id(3);
    private static final UUID TRANSPORT_ID = id(4);
    private static final UUID HEALTH_ID = id(5);
    private static final UUID EXPENSE_ID = id(6);
    private static final LocalDateTime DATE = LocalDateTime.parse("2026-11-30T12:30:00.123456789");
    private static final String FOOD = category(FOOD_ID, "Еда", "EXPENSE");
    private static final String EXPENSE_JSON = transaction(EXPENSE_ID, "3200.00", "EXPENSE", FOOD_ID);
    private static final String BUDGET = budget(FOOD_ID, "4000");
    private static final String VALID = document(FOOD, EXPENSE_JSON, BUDGET);

    @TempDir
    Path directory;

    @Test
    void shouldRejectNullArguments() {
        JsonWalletStorage storage = new JsonWalletStorage(directory);
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new JsonWalletStorage(null)),
                () -> assertThrows(NullPointerException.class, () -> storage.save(null)),
                () -> assertThrows(NullPointerException.class, () -> storage.load(null)));
    }

    @Test
    void shouldReturnEmptyForAbsentWalletAndRoundTripEmptyWallet() {
        Path walletDirectory = directory.resolve("private/wallets");
        JsonWalletStorage storage = new JsonWalletStorage(walletDirectory);
        assertTrue(storage.load(WALLET_ID).isEmpty());
        assertFalse(Files.exists(walletDirectory));

        Wallet empty = new Wallet(WALLET_ID);
        storage.save(empty);
        Wallet restored = new JsonWalletStorage(walletDirectory).load(WALLET_ID).orElseThrow();

        assertNotSame(empty, restored);
        assertEquals(WALLET_ID, restored.getId());
        assertTrue(restored.getTransactions().isEmpty());
        assertTrue(restored.getCategories().isEmpty());
        assertTrue(restored.getBudgets().isEmpty());
        assertEquals(BigDecimal.ZERO, restored.getBalance());
        assertTrue(Files.isRegularFile(walletDirectory.resolve(WALLET_ID + ".json")));
    }

    @Test
    void shouldRestoreAliceAccountWithOriginalWalletAndUsablePasswordHash() throws IOException {
        char[] password = "storage-integration-only-password".toCharArray();
        try {
            PasswordHasher hasher = new Pbkdf2PasswordHasher();
            Wallet original = new Wallet(WALLET_ID);
            original.addCategory(new Category(SALARY_ID, "Зарплата", INCOME));
            original.addCategory(new Category(FOOD_ID, "Еда", EXPENSE));
            original.addCategory(new Category(TRANSPORT_ID, "Транспорт", EXPENSE));
            original.addCategory(new Category(HEALTH_ID, "Здоровье", EXPENSE));
            original.addTransaction(new Transaction(id(7), decimal("5000.00"), INCOME, SALARY_ID, DATE));
            original.addTransaction(new Transaction(EXPENSE_ID, decimal("3200.125"), EXPENSE, FOOD_ID, DATE.minusDays(1)));
            original.addTransaction(new Transaction(id(8), decimal("1500.00"), EXPENSE, TRANSPORT_ID, DATE.plusNanos(1)));
            original.setBudget(FOOD_ID, decimal("4000"));
            original.setBudget(TRANSPORT_ID, decimal("1000"));
            original.setBudget(HEALTH_ID, decimal("500"));
            original.renameCategory(FOOD_ID, "Продукты");
            User alice = new User(id(9), "Alice", hasher.hash(password), original);

            Path accounts = directory.resolve("users.json");
            Path wallets = directory.resolve("wallets");
            new JsonUserStorage(accounts).saveAll(List.of(UserAccount.fromUser(alice)));
            new JsonWalletStorage(wallets).save(original);
            UserAccount account = new JsonUserStorage(accounts).loadAll().getFirst();
            Wallet restored = new JsonWalletStorage(wallets).load(account.walletId()).orElseThrow();
            User restoredAlice = new User(account.id(), account.username(), account.passwordHash(), restored);

            assertEquals(UserAccount.fromUser(alice), account);
            assertSame(restored, restoredAlice.getWallet());
            assertEquals(alice.getId(), restoredAlice.getId());
            assertEquals("alice", restoredAlice.getUsername());
            assertEquals(alice.getPasswordHash(), restoredAlice.getPasswordHash());
            assertTrue(hasher.verify(password, restoredAlice.getPasswordHash()));
            assertFalse(Files.readString(accounts).contains("storage-integration-only-password"));
            assertWalletState(original, restored);
            assertEquals(3, restored.getTransactions().size());
            assertEquals(4, restored.getCategories().size());
            assertEquals(3, restored.getBudgets().size());
            assertEquals("Продукты", restored.findCategoryById(FOOD_ID).orElseThrow().getName());
            assertEquals(decimal("5000.00"), restored.getTotalIncome());
            assertEquals(decimal("4700.125"), restored.getTotalExpenses());
            assertEquals(decimal("299.875"), restored.getBalance());
            assertEquals(decimal("799.875"), restored.getRemainingBudget(FOOD_ID));
            assertEquals(decimal("-500.00"), restored.getRemainingBudget(TRANSPORT_ID));
            assertEquals(decimal("500"), restored.getRemainingBudget(HEALTH_ID));

            String json = Files.readString(wallets.resolve(WALLET_ID + ".json"));
            assertTrue(json.contains("2026-11-30T12:30:00.123456789"));
            assertTrue(json.contains("Продукты"));
            for (String derived : List.of("balance", "totalIncome", "totalExpenses", "spent", "remaining", "alerts", "passwordHash")) {
                assertFalse(json.contains("\"" + derived + "\""));
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    @Test
    void shouldRoundTripScientificAmountsAndPreservePrecisionScaleAndNegativeBalance() throws IOException {
        Wallet wallet = new Wallet(WALLET_ID);
        wallet.addCategory(new Category(FOOD_ID, "Дом, ремонт", EXPENSE));
        wallet.setBudget(FOOD_ID, decimal("1E+3"));
        wallet.addTransaction(new Transaction(EXPENSE_ID, decimal("2E+3"), EXPENSE, FOOD_ID, DATE));
        wallet.addTransaction(new Transaction(id(7), decimal("0.1234567890123456789012345678900"), EXPENSE, FOOD_ID, DATE));
        wallet.addTransaction(new Transaction(id(8), decimal("1.234567890123456789E-999"), EXPENSE, FOOD_ID, DATE));
        JsonWalletStorage storage = new JsonWalletStorage(directory);

        storage.save(wallet);
        Wallet restored = storage.load(WALLET_ID).orElseThrow();

        assertWalletState(wallet, restored);
        assertEquals("Дом, ремонт", restored.findCategoryById(FOOD_ID).orElseThrow().getName());
        assertEquals(-3, restored.getTransactions().getFirst().getAmount().scale());
        assertEquals(-3, restored.findBudgetByCategoryId(FOOD_ID).orElseThrow().getLimit().scale());
        assertEquals(wallet.getBalance(), restored.getBalance());
        assertTrue(restored.getBalance().signum() < 0);
        assertEquals(wallet.getRemainingBudget(FOOD_ID), restored.getRemainingBudget(FOOD_ID));
        assertTrue(Files.readString(file()).contains("2E+3"));
    }

    @Test
    void shouldRoundTripLongNumericTokensWithoutReducingPrecision() {
        Wallet wallet = new Wallet(WALLET_ID);
        wallet.addCategory(new Category(FOOD_ID, "Еда", EXPENSE));
        BigDecimal longAmount = decimal("0." + "1234567890".repeat(150));
        wallet.addTransaction(new Transaction(EXPENSE_ID, longAmount, EXPENSE, FOOD_ID, DATE));
        wallet.setBudget(FOOD_ID, decimal("4.00E+350"));
        JsonWalletStorage storage = new JsonWalletStorage(directory);

        storage.save(wallet);

        assertWalletState(wallet, storage.load(WALLET_ID).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1E+1000000000", "1E-10001", "1E+2147483648", "1E-2147483649"})
    void shouldRejectUnsupportedAmountsWithoutLeakingParserDetails(String amount) throws IOException {
        Path file = directory.resolve(WALLET_ID + ".json");
        Files.writeString(file, document(FOOD, transaction(EXPENSE_ID, amount, "EXPENSE", FOOD_ID), BUDGET));
        StorageException failure = assertThrows(StorageException.class,
                () -> new JsonWalletStorage(directory).load(WALLET_ID));
        assertNull(failure.getCause());
        assertFalse(failure.getMessage().contains(amount));
    }

    @ParameterizedTest
    @ValueSource(strings = {"excessive-scale", "excessive-precision"})
    void shouldKeepOldWalletWhenNewAmountCannotBeLoaded(String kind) throws IOException {
        Path file = directory.resolve(WALLET_ID + ".json");
        JsonWalletStorage storage = new JsonWalletStorage(directory);
        Wallet wallet = new Wallet(WALLET_ID);
        wallet.addCategory(new Category(FOOD_ID, "Еда", TransactionType.EXPENSE));
        storage.save(wallet);
        byte[] previous = Files.readAllBytes(file);
        BigDecimal amount = switch (kind) {
            case "excessive-scale" -> new BigDecimal("1E+10001");
            case "excessive-precision" -> new BigDecimal("1".repeat(10_001));
            default -> throw new AssertionError(kind);
        };
        wallet.addTransaction(new Transaction(EXPENSE_ID, amount, TransactionType.EXPENSE, FOOD_ID, DATE));
        assertThrows(StorageException.class, () -> storage.save(wallet));
        assertArrayEquals(previous, Files.readAllBytes(file));
        assertTrue(storage.load(WALLET_ID).orElseThrow().getTransactions().isEmpty());
    }

    @Test
    void shouldWriteDeterministicallyReplaceOneSnapshotAndLoadIndependentInstances() throws IOException {
        Wallet first = new Wallet(WALLET_ID);
        first.addCategory(new Category(TRANSPORT_ID, "Транспорт", EXPENSE));
        first.addCategory(new Category(FOOD_ID, "Еда", EXPENSE));
        first.setBudget(TRANSPORT_ID, decimal("100"));
        first.setBudget(FOOD_ID, decimal("4000"));
        Wallet other = new Wallet(id(20));
        JsonWalletStorage storage = new JsonWalletStorage(directory);
        storage.save(first);
        storage.save(other);
        String initial = Files.readString(file());
        String categoryList = initial.substring(initial.indexOf("\"categories\""), initial.indexOf("\"transactions\""));
        String budgetList = initial.substring(initial.indexOf("\"budgets\""));
        assertTrue(categoryList.indexOf(FOOD_ID.toString()) < categoryList.indexOf(TRANSPORT_ID.toString()));
        assertTrue(budgetList.indexOf(FOOD_ID.toString()) < budgetList.indexOf(TRANSPORT_ID.toString()));
        storage.save(first);
        assertEquals(initial, Files.readString(file()));

        Wallet detached = storage.load(WALLET_ID).orElseThrow();
        detached.renameCategory(FOOD_ID, "Продукты");
        detached.setBudget(FOOD_ID, decimal("5000"));
        detached.addTransaction(new Transaction(EXPENSE_ID, decimal("3200"), EXPENSE, FOOD_ID, DATE));
        Wallet unchanged = storage.load(WALLET_ID).orElseThrow();
        assertNotSame(detached, unchanged);
        assertWalletState(first, unchanged);

        storage.save(detached);
        assertWalletState(detached, storage.load(WALLET_ID).orElseThrow());
        assertWalletState(other, storage.load(other.getId()).orElseThrow());
        assertWalletState(first, unchanged);
        assertEquals("Еда", first.findCategoryById(FOOD_ID).orElseThrow().getName());
        assertEquals(decimal("4000"), first.findBudgetByCategoryId(FOOD_ID).orElseThrow().getLimit());
        assertTrue(first.getTransactions().isEmpty());
    }

    @Test
    void shouldReadHandwrittenValidSchema() throws IOException {
        Files.writeString(file(), VALID);

        Wallet wallet = new JsonWalletStorage(directory).load(WALLET_ID).orElseThrow();

        assertEquals(DATE, wallet.getTransactions().getFirst().getCreatedAt());
        assertEquals(decimal("3200.00"), wallet.getTransactions().getFirst().getAmount());
        assertEquals(decimal("800.00"), wallet.getRemainingBudget(FOOD_ID));
    }

    @ParameterizedTest
    @MethodSource("invalidWalletDocuments")
    void shouldRejectMalformedSchemaAndInconsistentWallets(String content, String diagnosis) throws IOException {
        Files.writeString(file(), content);

        StorageException error = assertThrows(StorageException.class, () -> new JsonWalletStorage(directory).load(WALLET_ID));
        assertTrue(error.getMessage().contains(file().toString()));
        assertTrue(error.getMessage().contains(diagnosis), error::getMessage);
        assertEquals(content, Files.readString(file()));
    }

    private static Stream<Arguments> invalidWalletDocuments() {
        String invalidJson = "Invalid storage data";
        String invalidDomain = "Domain invariant violation";
        return Stream.of(
                Arguments.of("", invalidJson), Arguments.of("{", invalidJson),
                Arguments.of(VALID + " {}", invalidJson),
                Arguments.of(VALID.replace("\"schemaVersion\":1,", ""), "schemaVersion must be an integer"),
                Arguments.of(VALID.replace("\"schemaVersion\":1", "\"schemaVersion\":1.0"), "schemaVersion must be an integer"),
                Arguments.of(VALID.replace("\"schemaVersion\":1", "\"schemaVersion\":\"1\""), "schemaVersion must be an integer"),
                Arguments.of(VALID.replace("1,\"id\"", "1,\"schemaVersion\":1,\"id\""), "invalid JSON"),
                Arguments.of(VALID.replace(WALLET_ID.toString(), id(99).toString()), "wallet ID does not match"),
                Arguments.of(VALID.replace(WALLET_ID.toString(), "not-a-uuid"), "id must be a valid UUID"),
                Arguments.of(VALID.replace("\"budgets\":[" + BUDGET + "]", "\"budgets\":null"), "missing or null field budgets"),
                Arguments.of(VALID.replace(",\"budgets\":[" + BUDGET + "]", ""), "missing or null field budgets"),
                Arguments.of(VALID.replace("\"transactions\":[" + EXPENSE_JSON + "]", "\"transactions\":{}"),
                        "transactions must be an array"),
                Arguments.of(document("null", "", ""), invalidJson),
                Arguments.of(document(FOOD, "null", ""), invalidJson),
                Arguments.of(document(FOOD, "", "null"), invalidJson),
                Arguments.of(document(FOOD.replace("{", "{\"extra\":1,"), "", ""), "unexpected JSON field"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "null"), BUDGET), "missing or null field amount"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("\"type\":\"EXPENSE\",", ""), BUDGET), "missing or null field type"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "\"3200.00\""), BUDGET), "amount must be a JSON number"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "true"), BUDGET), "amount must be a JSON number"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "0"), BUDGET), invalidDomain),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "-1"), BUDGET), invalidDomain),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("3200.00", "NaN"), BUDGET), "invalid JSON"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("\"EXPENSE\"", "1"), BUDGET), "type must be a string"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("EXPENSE", "REFUND"), BUDGET), "unknown transaction type"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("EXPENSE", "INCOME"), BUDGET), invalidDomain),
                Arguments.of(document("", EXPENSE_JSON, ""), invalidDomain),
                Arguments.of(document(FOOD, EXPENSE_JSON + "," + EXPENSE_JSON, ""), invalidDomain),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("2026-11-30", "2026-02-30"), BUDGET), "ISO-8601 local date-time"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace(DATE.toString(), DATE + "Z"), BUDGET), "ISO-8601 local date-time"),
                Arguments.of(document(FOOD, EXPENSE_JSON.replace("\"" + DATE + "\"", "[2026,11,30,12,30,0]"), BUDGET),
                        "createdAt must be a string"),
                Arguments.of(document(FOOD + "," + category(FOOD_ID, "Продукты", "EXPENSE"), "", ""), invalidDomain),
                Arguments.of(document(FOOD + "," + category(id(99), "еДА", "EXPENSE"), "", ""), invalidDomain),
                Arguments.of(document(category(FOOD_ID, " ", "EXPENSE"), "", ""), invalidDomain),
                Arguments.of(document(FOOD, "", BUDGET + "," + budget(FOOD_ID, "5000")), "duplicate budget"),
                Arguments.of(document(FOOD, "", budget(id(99), "4000")), invalidDomain),
                Arguments.of(document(FOOD.replace("EXPENSE", "INCOME"), "", BUDGET), invalidDomain),
                Arguments.of(document(FOOD, "", budget(FOOD_ID, "0")), invalidDomain),
                Arguments.of(document(FOOD, "", budget(FOOD_ID, "-1")), invalidDomain),
                Arguments.of(document(FOOD, "", budget(FOOD_ID, "\"4000\"")), "limit must be a JSON number"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, -1})
    void shouldReportUnsupportedVersion(int version) throws IOException {
        Files.writeString(file(), VALID.replace("\"schemaVersion\":1", "\"schemaVersion\":" + version));
        StorageException error = assertThrows(StorageException.class, () -> new JsonWalletStorage(directory).load(WALLET_ID));
        assertTrue(error.getMessage().contains("Unsupported schema version"));
    }

    @Test
    void shouldReportReadAndWriteErrorsWithoutRemovingOtherData() throws IOException {
        Path target = Files.createDirectory(file());
        Path existing = Files.writeString(target.resolve("keep.txt"), "keep");
        JsonWalletStorage storage = new JsonWalletStorage(directory);

        StorageException readError = assertThrows(StorageException.class, () -> storage.load(WALLET_ID));
        StorageException writeError = assertThrows(StorageException.class, () -> storage.save(new Wallet(WALLET_ID)));
        assertTrue(readError.getMessage().contains("Cannot read storage file"));
        assertTrue(writeError.getMessage().contains("Cannot write storage file"));
        assertInstanceOf(IOException.class, readError.getCause());
        assertInstanceOf(IOException.class, writeError.getCause());
        assertEquals("keep", Files.readString(existing));
    }

    private Path file() {
        return directory.resolve(WALLET_ID + ".json");
    }

    private static void assertWalletState(Wallet expected, Wallet actual) {
        assertEquals(expected.getId(), actual.getId());
        Map<UUID, Category> categories = actual.getCategories();
        assertEquals(expected.getCategories().keySet(), categories.keySet());
        expected.getCategories().forEach((id, category) -> {
            assertEquals(category.getName(), categories.get(id).getName());
            assertEquals(category.getType(), categories.get(id).getType());
        });
        List<Transaction> expectedTransactions = expected.getTransactions();
        List<Transaction> actualTransactions = actual.getTransactions();
        assertEquals(expectedTransactions.size(), actualTransactions.size());
        for (int index = 0; index < expectedTransactions.size(); index++) {
            Transaction transaction = expectedTransactions.get(index);
            Transaction restored = actualTransactions.get(index);
            assertEquals(transaction.getId(), restored.getId());
            assertEquals(transaction.getAmount(), restored.getAmount());
            assertEquals(transaction.getType(), restored.getType());
            assertEquals(transaction.getCategoryId(), restored.getCategoryId());
            assertEquals(transaction.getCreatedAt(), restored.getCreatedAt());
        }
        Map<UUID, Budget> budgets = actual.getBudgets();
        assertEquals(expected.getBudgets().keySet(), budgets.keySet());
        expected.getBudgets().forEach((id, budget) -> {
            assertEquals(budget.getCategoryId(), budgets.get(id).getCategoryId());
            assertEquals(budget.getLimit(), budgets.get(id).getLimit());
        });
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static UUID id(int suffix) {
        return new UUID(0, suffix);
    }

    private static String category(UUID id, String name, String type) {
        return "{\"id\":\"%s\",\"name\":\"%s\",\"type\":\"%s\"}".formatted(id, name, type);
    }

    private static String transaction(UUID id, String amount, String type, UUID categoryId) {
        return """
                {"id":"%s","amount":%s,"type":"%s","categoryId":"%s","createdAt":"%s"}"""
                .formatted(id, amount, type, categoryId, DATE);
    }

    private static String budget(UUID categoryId, String limit) {
        return "{\"categoryId\":\"%s\",\"limit\":%s}".formatted(categoryId, limit);
    }

    private static String document(String categories, String transactions, String budgets) {
        return """
                {"schemaVersion":1,"id":"%s","categories":[%s],"transactions":[%s],"budgets":[%s]}"""
                .formatted(WALLET_ID, categories, transactions, budgets);
    }
}

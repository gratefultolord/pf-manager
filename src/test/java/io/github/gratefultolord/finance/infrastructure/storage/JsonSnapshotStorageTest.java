package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonSnapshotStorageTest {
    private static final UUID ABSENT = UUID.fromString("12345678-0000-0000-0000-000000000001");
    private static final LocalDateTime DATE = LocalDateTime.parse("2026-11-30T12:30:00.123456789");

    @TempDir
    Path directory;

    private Path currentFile;
    private JsonSnapshotStorage storage;

    @BeforeEach
    void setUp() {
        currentFile = directory.resolve("CURRENT");
        storage = new JsonSnapshotStorage(directory);
    }

    @Test
    void shouldLoadNewDirectoryAndSaveExplicitEmptySnapshot() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertEquals(List.of(), storage.loadAll());
            assertFalse(Files.exists(currentFile));
            storage.saveAll(List.of());
            assertEquals(List.of(), new JsonSnapshotStorage(directory).loadAll());
            assertNull(previous());
            assertTrue(Files.isRegularFile(generation(current()).resolve("users.json")));
            assertTrue(Files.isDirectory(generation(current()).resolve("wallets")));
        }
    }

    @Test
    void shouldRoundTripAllUsersAndRetainCredentialsAndExactWalletState() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();
        char[] password = "test-only-roundtrip".toCharArray();
        try (StorageLock lock = StorageLock.acquire(directory)) {
            String hash = hasher.hash(password);
            User alice = User.create("Alice", hash);
            User bob = User.create("Bob", hash);
            Category category = Category.create("Продукты", EXPENSE);
            alice.getWallet().addCategory(category);
            Transaction transaction = new Transaction(UUID.randomUUID(), new BigDecimal("3200.12500"),
                    EXPENSE, category.getId(), DATE);
            alice.getWallet().addTransaction(transaction);
            alice.getWallet().setBudget(category.getId(), new BigDecimal("4E+3"));

            storage.saveAll(List.of(alice));
            assertEquals(alice.getId(), storage.loadAll().getFirst().getId());
            storage.saveAll(List.of(bob, alice));
            List<User> loaded = new JsonSnapshotStorage(directory).loadAll();
            assertEquals(List.of(bob.getId(), alice.getId()), loaded.stream().map(User::getId).toList());
            User restored = loaded.getLast();
            assertEquals("alice", restored.getUsername());
            assertEquals(hash, restored.getPasswordHash());
            assertTrue(hasher.verify(password, restored.getPasswordHash()));
            assertNotSame(alice.getWallet(), restored.getWallet());
            assertEquals(alice.getWallet().getId(), restored.getWallet().getId());
            assertEquals(bob.getWallet().getId(), loaded.getFirst().getWallet().getId());
            assertEquals(category.getName(), restored.getWallet().getCategories().get(category.getId()).getName());
            Transaction actual = restored.getWallet().getTransactions().getFirst();
            assertEquals(transaction.getId(), actual.getId());
            assertEquals(transaction.getAmount(), actual.getAmount());
            assertEquals(category.getId(), actual.getCategoryId());
            assertEquals(DATE, actual.getCreatedAt());
            assertEquals(new BigDecimal("4E+3"), restored.getWallet().getBudgets().get(category.getId()).getLimit());
            assertThrows(UnsupportedOperationException.class, () -> loaded.add(alice));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    @Test
    void shouldKeepPublishedGenerationsUnchangedAndIgnoreUnpublishedDirectory() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            User bob = user("bob");
            storage.saveAll(List.of(alice));
            UUID first = current();
            byte[] accounts = Files.readAllBytes(generation(first).resolve("users.json"));
            byte[] wallet = Files.readAllBytes(wallet(first, alice));
            storage.saveAll(List.of(alice, bob));
            UUID second = current();
            assertEquals(first, previous());
            assertNotEquals(first, second);

            storage.saveAll(List.of(bob));
            assertEquals(second, previous());
            Files.createDirectory(generation(ABSENT));
            assertEquals(List.of("bob"), usernames(storage));
            assertArrayEquals(accounts, Files.readAllBytes(generation(first).resolve("users.json")));
            assertArrayEquals(wallet, Files.readAllBytes(wallet(first, alice)));
        }
    }

    @Test
    void shouldRejectDuplicateAccountsBeforeCreatingAnotherGeneration() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            storage.saveAll(List.of(alice));
            UUID first = current();
            User sameId = new User(alice.getId(), "bob", "test-hash", Wallet.create());
            User sameWallet = new User(UUID.randomUUID(), "bob", "test-hash", alice.getWallet());
            for (User duplicate : List.of(sameId, sameWallet, user("Alice"))) {
                assertThrows(IllegalArgumentException.class, () -> storage.saveAll(List.of(alice, duplicate)));
            }
            assertEquals(first, current());
            try (var entries = Files.list(directory.resolve("generations"))) {
                assertEquals(1, entries.count());
            }
        }
    }

    @Test
    void shouldRejectAnInterruptedFirstSaveOnTheNextOpen() {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            JsonSnapshotStorage failing = new JsonSnapshotStorage(directory, path -> {
                throw new StorageException("interrupted first write");
            });
            assertThrows(StorageException.class, () -> failing.saveAll(List.of(user("alice"))));
        }

        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertFalse(Files.exists(currentFile));
            assertThrows(StorageException.class, new JsonSnapshotStorage(directory)::loadAll);
            assertThrows(StorageException.class, () -> storage.saveAll(List.of()));
            assertFalse(Files.exists(currentFile));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{", "{}", "[]",
            "{\"schemaVersion\":2,\"currentGeneration\":\"$id\",\"previousGeneration\":null}",
            "{\"schemaVersion\":\"1\",\"currentGeneration\":\"$id\",\"previousGeneration\":null}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"../../outside\",\"previousGeneration\":null}",
            "{\"schemaVersion\":1,\"currentGeneration\":17,\"previousGeneration\":null}",
            "{\"schemaVersion\":1,\"currentGeneration\":null,\"previousGeneration\":null}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\"}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\",\"previousGeneration\":\"$id\"}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\",\"previousGeneration\":false}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\",\"previousGeneration\":null,\"other\":1}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\",\"previousGeneration\":null,\"previousGeneration\":null}",
            "{\"schemaVersion\":1,\"currentGeneration\":\"$id\",\"previousGeneration\":null} {}"
    })
    void shouldRejectInvalidPointerWithoutWriting(String format) throws IOException {
        String content = format.replace("$id", ABSENT.toString());
        try (StorageLock lock = StorageLock.acquire(directory)) {
            Files.writeString(currentFile, content);
            assertThrows(StorageException.class, storage::loadAll);
            assertThrows(StorageException.class, storage::recoverPrevious);
            assertThrows(StorageException.class, () -> storage.saveAll(List.of()));
            assertEquals(content, Files.readString(currentFile));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-generation", "missing-users", "missing-wallet", "broken-wallet", "wrong-wallet-id"})
    void shouldFailWholeLoadWhenAnyReferencedFileIsMissingOrInvalid(String problem) throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            User bob = user("bob");
            storage.saveAll(List.of(alice, bob));
            UUID active = current();
            Path bobWallet = wallet(active, bob);
            Path broken = switch (problem) {
                case "missing-generation" -> Files.move(generation(active), generation(ABSENT));
                case "missing-users" -> Files.move(generation(active).resolve("users.json"), directory.resolve("saved-users"));
                case "missing-wallet" -> Files.move(bobWallet, directory.resolve("saved-wallet"));
                case "broken-wallet" -> Files.writeString(bobWallet, "{");
                case "wrong-wallet-id" -> Files.copy(wallet(active, alice), bobWallet,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                default -> throw new AssertionError(problem);
            };
            assertThrows(StorageException.class, storage::loadAll);
            assertTrue(Files.exists(broken));
            assertEquals(active, current());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRejectNonRegularSnapshotFilesWithoutPublishing(boolean accounts) throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            storage.saveAll(List.of(alice));
            UUID active = current();
            byte[] pointer = Files.readAllBytes(currentFile);
            Path file = accounts ? generation(active).resolve("users.json") : wallet(active, alice);
            Files.delete(file);
            Files.createDirectory(file);

            StorageException failure = assertThrows(StorageException.class, storage::loadAll);

            assertEquals("Storage path is not a regular file", failure.getCause().getMessage());
            assertArrayEquals(pointer, Files.readAllBytes(currentFile));
            assertTrue(Files.isDirectory(file));
        }
    }

    @Test
    void shouldRecoverAfterValidatingPreviousEvenIfCurrentIsDamaged() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            User bob = user("bob");
            storage.saveAll(List.of(alice));
            UUID first = current();
            storage.saveAll(List.of(alice, bob));
            UUID second = current();
            byte[] expected = Files.readAllBytes(generation(first).resolve("users.json"));
            Files.delete(wallet(second, bob));

            assertThrows(StorageException.class, storage::loadAll);
            storage.recoverPrevious();
            assertEquals(first, current());
            assertNull(previous());
            assertEquals(List.of("alice"), usernames(storage));
            assertTrue(Files.isDirectory(generation(second)));
            assertArrayEquals(expected, Files.readAllBytes(generation(first).resolve("users.json")));
        }
    }

    @Test
    void shouldRejectMalformedPasswordEncodingWhenLoadingOrRecovering() throws IOException {
        String badEncoding = "malformed-test-encoding";
        var production = JsonSnapshotStorage.withPasswordHashValidation(directory, Pbkdf2PasswordHasher::validateEncoding);
        try (StorageLock lock = StorageLock.acquire(directory)) {
            storage.saveAll(List.of(User.create("alice", badEncoding)));
            byte[] malformedPointer = Files.readAllBytes(currentFile);
            StorageException failure = assertThrows(StorageException.class, production::loadAll);
            assertTrue(failure.getMessage().contains("Invalid password encoding"));
            assertFalse(failure.getMessage().contains(badEncoding));
            assertNull(failure.getCause());
            assertArrayEquals(malformedPointer, Files.readAllBytes(currentFile));

            char[] password = "test-only-password".toCharArray();
            try {
                production.saveAll(List.of(User.create("alice", new Pbkdf2PasswordHasher().hash(password))));
            } finally {
                Arrays.fill(password, '\0');
            }
            byte[] healthyPointer = Files.readAllBytes(currentFile);
            assertThrows(StorageException.class, production::recoverPrevious);
            assertArrayEquals(healthyPointer, Files.readAllBytes(currentFile));
            assertEquals(List.of("alice"), usernames(production));
        }
    }

    @Test
    void shouldNeverReplacePointerWithoutAValidPreviousSnapshot() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            User alice = user("alice");
            storage.saveAll(List.of(alice));
            UUID first = current();
            byte[] initial = Files.readAllBytes(currentFile);
            assertThrows(StorageException.class, storage::recoverPrevious);
            assertArrayEquals(initial, Files.readAllBytes(currentFile));

            storage.saveAll(List.of());
            Files.writeString(wallet(first, alice), "{");
            byte[] latest = Files.readAllBytes(currentFile);
            assertThrows(StorageException.class, storage::recoverPrevious);
            assertArrayEquals(latest, Files.readAllBytes(currentFile));
            assertEquals(List.of(), storage.loadAll());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 4})
    void shouldKeepLastCommitAcrossFailuresBeforePublication(int failAt) throws IOException {
        User alice = user("alice");
        User bob = user("bob");
        User carol = user("carol");
        byte[] previousPointer;
        byte[] previousAccounts;
        Path previousAccountsFile;
        List<String> checkpoints = new ArrayList<>();
        try (StorageLock lock = StorageLock.acquire(directory)) {
            storage.saveAll(List.of(alice, bob));
            previousPointer = Files.readAllBytes(currentFile);
            previousAccountsFile = generation(current()).resolve("users.json");
            previousAccounts = Files.readAllBytes(previousAccountsFile);
            AtomicInteger index = new AtomicInteger();
            JsonSnapshotStorage failing = new JsonSnapshotStorage(directory, path -> {
                checkpoints.add(path.getFileName().toString());
                if (index.getAndIncrement() == failAt) {
                    throw new StorageException("injected snapshot failure");
                }
            });
            assertThrows(StorageException.class, () -> failing.saveAll(List.of(alice, bob, carol)));
        }

        try (StorageLock lock = StorageLock.acquire(directory)) {
            List<String> allCheckpoints = List.of("users.json", alice.getWallet().getId() + ".json",
                    bob.getWallet().getId() + ".json", carol.getWallet().getId() + ".json", "CURRENT");
            assertEquals(allCheckpoints.subList(0, failAt + 1), checkpoints);
            assertArrayEquals(previousPointer, Files.readAllBytes(currentFile));
            assertArrayEquals(previousAccounts, Files.readAllBytes(previousAccountsFile));
            List<User> restored = new JsonSnapshotStorage(directory).loadAll();
            assertEquals(List.of(alice.getId(), bob.getId()), restored.stream().map(User::getId).toList());
            assertEquals(List.of(alice.getWallet().getId(), bob.getWallet().getId()),
                    restored.stream().map(user -> user.getWallet().getId()).toList());
        }
    }

    @Test
    void shouldReportActualMoveFailureWhenCurrentIsObstructedAndCleanTemporaryFile() throws IOException {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            JsonSnapshotStorage obstructed = new JsonSnapshotStorage(directory, path -> {
                if (path.equals(currentFile)) {
                    try {
                        Files.createDirectory(path);
                        Files.writeString(path.resolve("obstruction"), "must remain");
                    } catch (IOException error) {
                        throw new AssertionError(error);
                    }
                }
            });
            StorageException failure = assertThrows(StorageException.class,
                    () -> obstructed.saveAll(List.of(user("alice"))));

            assertInstanceOf(IOException.class, failure.getCause());
            assertEquals("must remain", Files.readString(currentFile.resolve("obstruction")));
            try (var files = Files.list(directory)) {
                assertFalse(files.anyMatch(path -> path.getFileName().toString().startsWith(".pf-manager-")));
            }
            assertThrows(StorageException.class, storage::loadAll);
        }
    }

    @Test
    void shouldRefusePublicationIfValidationFindsMissingWallet() throws IOException {
        User alice = user("alice");
        User bob = user("bob");
        try (StorageLock lock = StorageLock.acquire(directory)) {
            storage.saveAll(List.of(alice));
            byte[] published = Files.readAllBytes(currentFile);
            Path aliceFilename = Path.of(alice.getWallet().getId() + ".json");
            JsonSnapshotStorage incomplete = new JsonSnapshotStorage(directory, path -> {
                if (path.getFileName().toString().equals(bob.getWallet().getId() + ".json")) {
                    try {
                        Files.delete(path.resolveSibling(aliceFilename));
                    } catch (IOException error) {
                        throw new AssertionError(error);
                    }
                }
            });

            assertTrue(assertThrows(StorageException.class, () -> incomplete.saveAll(List.of(alice, bob)))
                    .getMessage().contains("required wallet is missing"));
            assertArrayEquals(published, Files.readAllBytes(currentFile));
            assertEquals(List.of("alice"), usernames(storage));
        }
    }

    private UUID current() {
        return UUID.fromString(StorageJson.readDocument(currentFile).orElseThrow().get("currentGeneration").textValue());
    }

    private UUID previous() {
        String value = StorageJson.readDocument(currentFile).orElseThrow().get("previousGeneration").textValue();
        return value == null ? null : UUID.fromString(value);
    }

    private Path generation(UUID id) {
        return directory.resolve("generations").resolve(id.toString());
    }

    private Path wallet(UUID generation, User user) {
        return generation(generation).resolve("wallets").resolve(user.getWallet().getId() + ".json");
    }

    private static User user(String username) {
        return User.create(username, "test-only-hash");
    }

    private static List<String> usernames(JsonSnapshotStorage storage) {
        return storage.loadAll().stream().map(User::getUsername).toList();
    }
}

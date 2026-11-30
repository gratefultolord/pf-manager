package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.UserAccount;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonUserStorageTest {
    private static final String HASH = "synthetic-hash-content";
    private static final UUID ALICE_ID = id(1);
    private static final UUID ALICE_WALLET = id(2);
    private static final String ALICE_JSON = entry(ALICE_ID, "Alice", HASH, ALICE_WALLET);

    @TempDir
    Path directory;

    @Test
    void shouldRejectNullArguments() {
        JsonUserStorage storage = new JsonUserStorage(directory.resolve("users.json"));
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new JsonUserStorage(null)),
                () -> assertThrows(NullPointerException.class, () -> storage.saveAll(null)),
                () -> assertThrows(NullPointerException.class,
                        () -> storage.saveAll(Arrays.asList(account(1, "alice", 2), null))));
    }

    @Test
    void shouldReturnEmptyImmutableListForAbsentFileWithoutCreatingIt() {
        Path file = directory.resolve("missing/users.json");
        List<UserAccount> accounts = new JsonUserStorage(file).loadAll();

        assertEquals(List.of(), accounts);
        assertFalse(Files.exists(file.getParent()));
        assertThrows(UnsupportedOperationException.class, () -> accounts.add(account(1, "alice", 2)));
    }

    @Test
    void shouldRoundTripAccountsInInputOrderAndReplaceWholeSnapshotIncludingEmptyList() throws IOException {
        Path file = directory.resolve("private/accounts/users.json");
        JsonUserStorage storage = new JsonUserStorage(file);
        UserAccount alice = account(1, "Alice", 2);
        UserAccount bob = account(3, "bob", 4);

        storage.saveAll(List.of(bob, alice));

        List<UserAccount> restored = new JsonUserStorage(file).loadAll();
        assertEquals(List.of(bob, alice), restored);
        assertEquals(new UserAccount(ALICE_ID, "alice", HASH, ALICE_WALLET), restored.getLast());
        assertThrows(UnsupportedOperationException.class, restored::clear);
        String first = Files.readString(file);
        assertTrue(first.indexOf(bob.id().toString()) < first.indexOf(alice.id().toString()));
        assertFalse(first.contains("\"wallet\""));
        assertFalse(first.contains("\"password\""));
        storage.saveAll(List.of(bob, alice));
        assertEquals(first, Files.readString(file));

        storage.saveAll(List.of(alice));
        assertEquals(List.of(alice), storage.loadAll());
        storage.saveAll(List.of());
        assertTrue(Files.isRegularFile(file));
        assertTrue(Files.readString(file).contains("\"schemaVersion\""));
        assertEquals(List.of(), storage.loadAll());
    }

    @ParameterizedTest
    @MethodSource("duplicates")
    void shouldRejectDuplicatesOnWriteAndLoadAndKeepPreviousSnapshot(UserAccount duplicate, String duplicateEntry)
            throws IOException {
        Path file = directory.resolve("users.json");
        JsonUserStorage storage = new JsonUserStorage(file);
        UserAccount alice = account(1, "Alice", 2);
        storage.saveAll(List.of(alice));
        String previous = Files.readString(file);

        assertThrows(IllegalArgumentException.class, () -> storage.saveAll(List.of(alice, duplicate)));
        assertEquals(previous, Files.readString(file));
        assertEquals(List.of(alice), storage.loadAll());

        Files.writeString(file, document(ALICE_JSON + "," + duplicateEntry));
        StorageException error = assertThrows(StorageException.class, storage::loadAll);
        assertTrue(error.getMessage().contains("Domain invariant violation"));
        assertTrue(error.getMessage().contains("duplicate"));
    }

    private static Stream<Arguments> duplicates() {
        return Stream.of(
                Arguments.of(account(1, "bob", 4), entry(ALICE_ID, "bob", HASH, id(4))),
                Arguments.of(account(3, "ALICE", 4), entry(id(3), "ALICE", HASH, id(4))),
                Arguments.of(account(3, "bob", 2), entry(id(3), "bob", HASH, ALICE_WALLET)));
    }

    @ParameterizedTest
    @MethodSource("invalidDocuments")
    void shouldRejectInvalidDocumentsWithoutOverwritingThem(String content) throws IOException {
        Path file = Files.writeString(directory.resolve("users.json"), content);

        StorageException error = assertThrows(StorageException.class, () -> new JsonUserStorage(file).loadAll());
        assertTrue(error.getMessage().contains(file.toString()));
        assertEquals(content, Files.readString(file));
    }

    private static Stream<String> invalidDocuments() {
        return Stream.of("", " ", "{", "null", "[]", "{\"users\":[]}", "{\"schemaVersion\":1}",
                "{\"schemaVersion\":null,\"users\":[]}", "{\"schemaVersion\":\"1\",\"users\":[]}",
                "{\"schemaVersion\":1.0,\"users\":[]}", "{\"schemaVersion\":true,\"users\":[]}",
                "{\"schemaVersion\":1,\"users\":null}", "{\"schemaVersion\":1,\"users\":{}}",
                "{\"schemaVersion\":1,\"users\":[],\"extra\":0}",
                "{\"schemaVersion\":1,\"schemaVersion\":1,\"users\":[]}",
                document("") + " {}", document("null"), document("1"),
                document(ALICE_JSON.replace("\"username\":\"Alice\",", "")),
                document(ALICE_JSON.replace("\"Alice\"", "null")),
                document(ALICE_JSON.replace("\"Alice\"", "123")),
                document(ALICE_JSON.replace(HASH, " ")),
                document(ALICE_JSON.replace("\"" + HASH + "\"", "false")),
                document(ALICE_JSON.replace("\"" + HASH + "\"", "null")),
                document(ALICE_JSON.replace(ALICE_ID.toString(), "1-1-1-1-1")),
                document(ALICE_JSON.replace(ALICE_WALLET.toString(), "bad-uuid")),
                document(ALICE_JSON.replace("Alice", "invalid username")),
                document(ALICE_JSON.replace("{", "{\"username\":\"bob\",")),
                document(ALICE_JSON.replace("{", "{\"extra\":true,")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "2", "99999999999999999999999999"})
    void shouldReportUnsupportedVersionSeparately(String version) throws IOException {
        Path file = Files.writeString(directory.resolve("users.json"),
                "{\"schemaVersion\":" + version + ",\"users\":[]}");

        StorageException error = assertThrows(StorageException.class, () -> new JsonUserStorage(file).loadAll());
        assertTrue(error.getMessage().contains("Unsupported schema version"));
    }

    @Test
    void shouldRejectOversizedAndOverNestedDocumentsWithoutSecretData() throws IOException {
        Path file = directory.resolve("users.json");
        JsonUserStorage storage = new JsonUserStorage(file);
        try (var channel = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.WRITE)) {
            channel.position(StorageJson.MAX_DOCUMENT_BYTES);
            channel.write(java.nio.ByteBuffer.wrap(new byte[] {1}));
        }
        StorageException size = assertThrows(StorageException.class, storage::loadAll);
        assertTrue(size.getMessage().contains("document exceeds"));
        assertNull(size.getCause());

        Files.writeString(file, "{\"schemaVersion\":1,\"users\":" + "[".repeat(32)
                + "\"test-only-secret\"" + "]".repeat(32) + "}");
        StorageException depth = assertThrows(StorageException.class, storage::loadAll);
        assertTrue(depth.getMessage().contains("invalid JSON"));
        assertFalse(depth.getMessage().contains("test-only-secret"));
        assertNull(depth.getCause());
    }

    @Test
    void shouldRejectInvalidUtf8() throws IOException {
        Path file = Files.write(directory.resolve("users.json"), new byte[]{(byte) 0xc3, 0x28});
        StorageException error = assertThrows(StorageException.class, () -> new JsonUserStorage(file).loadAll());
        assertTrue(error.getMessage().contains("invalid UTF-8"));
    }

    @Test
    void shouldReportFilesystemErrorsInsteadOfMissingData() throws IOException {
        Path file = Files.createDirectory(directory.resolve("users.json"));
        Files.writeString(file.resolve("keep.txt"), "keep");
        JsonUserStorage storage = new JsonUserStorage(file);

        StorageException readError = assertThrows(StorageException.class, storage::loadAll);
        StorageException writeError = assertThrows(StorageException.class, () -> storage.saveAll(List.of()));
        assertTrue(readError.getMessage().contains("Cannot read storage file"));
        assertTrue(writeError.getMessage().contains("Cannot write storage file"));
        assertInstanceOf(IOException.class, readError.getCause());
        assertEquals("keep", Files.readString(file.resolve("keep.txt")));
    }

    @Test
    void shouldKeepSecretsOutOfExceptionMessagesAndCauses() throws IOException {
        Path file = directory.resolve("users.json");
        String hash = "sensitive-synthetic-hash";
        String invalid = document(ALICE_JSON.replace("\"" + HASH + "\"", hash));
        Files.writeString(file, invalid);

        StorageException error = assertThrows(StorageException.class, () -> new JsonUserStorage(file).loadAll());
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        assertFalse(trace.toString().contains(hash));
        assertFalse(trace.toString().contains(invalid));
        assertTrue(error.getMessage().contains("invalid JSON"));
    }

    private static UserAccount account(int userId, String username, int walletId) {
        return new UserAccount(id(userId), username, HASH, id(walletId));
    }

    private static UUID id(int suffix) {
        return new UUID(0, suffix);
    }

    private static String entry(UUID id, String username, String hash, UUID walletId) {
        return """
                {"id":"%s","username":"%s","passwordHash":"%s","walletId":"%s"}""".formatted(id, username, hash, walletId);
    }

    private static String document(String users) {
        return "{\"schemaVersion\":1,\"users\":[" + users + "]}";
    }
}

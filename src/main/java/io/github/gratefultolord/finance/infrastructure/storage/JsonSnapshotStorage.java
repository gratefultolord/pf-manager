package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.UserAccount;
import io.github.gratefultolord.finance.core.model.Wallet;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Stores complete, immutable generations. The caller must hold a {@link StorageLock}. */
public final class JsonSnapshotStorage {
    private final Path directory;
    private final Path currentFile;
    private final Path generations;
    private final Consumer<Path> beforeWrite;
    private final Consumer<String> validatePasswordHash;

    public static JsonSnapshotStorage withPasswordHashValidation(Path directory, Consumer<String> validator) {
        return new JsonSnapshotStorage(directory, path -> { }, validator);
    }

    public JsonSnapshotStorage(Path directory) {
        this(directory, path -> { });
    }

    // Package-private checkpoint for testing interrupted writes.
    JsonSnapshotStorage(Path directory, Consumer<Path> beforeWrite) {
        this(directory, beforeWrite, hash -> { });
    }

    private JsonSnapshotStorage(Path directory, Consumer<Path> beforeWrite, Consumer<String> validatePasswordHash) {
        this.directory = Objects.requireNonNull(directory, "directory must not be null");
        this.currentFile = directory.resolve("CURRENT");
        this.generations = directory.resolve("generations");
        this.beforeWrite = Objects.requireNonNull(beforeWrite, "beforeWrite must not be null");
        this.validatePasswordHash = Objects.requireNonNull(validatePasswordHash, "validatePasswordHash must not be null");
    }

    public List<User> loadAll() {
        return readPointer().map(pointer -> loadGeneration(pointer.current())).orElseGet(List::of);
    }

    public void saveAll(List<User> users) {
        List<User> snapshot = List.copyOf(users);
        List<UserAccount> accounts = snapshot.stream().map(UserAccount::fromUser).toList();
        JsonUserStorage.validateUniqueness(accounts);
        UUID previous = readPointer().map(Pointer::current).orElse(null);
        UUID generation = UUID.randomUUID();
        Path generationDirectory = generations.resolve(generation.toString());
        Path accountsFile = generationDirectory.resolve("users.json");
        Path walletsDirectory = generationDirectory.resolve("wallets");
        try {
            Files.createDirectories(generations);
            Files.createDirectory(generationDirectory);
            Files.createDirectory(walletsDirectory);
        } catch (IOException | SecurityException error) {
            throw new StorageException("Cannot create storage generation: " + generationDirectory, error);
        }

        beforeWrite.accept(accountsFile);
        new JsonUserStorage(accountsFile).saveAll(accounts);
        JsonWalletStorage wallets = new JsonWalletStorage(walletsDirectory);
        for (User user : snapshot) {
            Wallet wallet = user.getWallet();
            beforeWrite.accept(walletsDirectory.resolve(wallet.getId() + ".json"));
            wallets.save(wallet);
        }
        loadGeneration(generation);
        publish(generation, previous);
    }

    /**
     * Activates the validated previous generation while retaining all existing generation files.
     * The new pointer clears the recovery slot because the displaced generation may be damaged.
     */
    public void recoverPrevious() {
        UUID previous = readPointer().map(Pointer::previous)
                .orElseThrow(() -> StorageJson.invalid(currentFile, "no previous generation to recover"));
        loadGeneration(previous);
        publish(previous, null);
    }

    private List<User> loadGeneration(UUID generation) {
        Path path = generations.resolve(generation.toString());
        requireDirectory(path, "generation directory is missing or invalid");
        Path accountsFile = path.resolve("users.json");
        List<UserAccount> accounts = new JsonUserStorage(accountsFile).loadRequired();
        Path walletsDirectory = path.resolve("wallets");
        requireDirectory(walletsDirectory, "wallets directory is missing or invalid");
        JsonWalletStorage wallets = new JsonWalletStorage(walletsDirectory);
        List<User> users = new ArrayList<>(accounts.size());
        for (UserAccount account : accounts) {
            try {
                validatePasswordHash.accept(account.passwordHash());
            } catch (IllegalArgumentException error) {
                throw new StorageException("Invalid password encoding in " + accountsFile);
            }
            Wallet wallet = wallets.load(account.walletId())
                    .orElseThrow(() -> StorageJson.invalid(walletsDirectory.resolve(account.walletId() + ".json"),
                            "required wallet is missing"));
            users.add(new User(account.id(), account.username(), account.passwordHash(), wallet));
        }
        return List.copyOf(users);
    }

    private Optional<Pointer> readPointer() {
        Optional<BasicFileAttributes> attributes = attributes(currentFile);
        if (attributes.isEmpty()) {
            requireNewDirectory();
            return Optional.empty();
        }
        if (!attributes.orElseThrow().isRegularFile()) {
            throw StorageJson.invalid(currentFile, "CURRENT must be a regular file");
        }
        var document = StorageJson.readDocument(currentFile)
                .orElseThrow(() -> StorageJson.invalid(currentFile, "CURRENT disappeared while being read"));
        StorageJson.requireShape(document, currentFile, "schemaVersion", "currentGeneration", "previousGeneration");
        UUID current = StorageJson.uuid(document, "currentGeneration", currentFile);
        UUID previous = document.get("previousGeneration").isNull()
                ? null : StorageJson.uuid(document, "previousGeneration", currentFile);
        if (current.equals(previous)) {
            throw StorageJson.invalid(currentFile, "current and previous generations must differ");
        }
        return Optional.of(new Pointer(current, previous));
    }

    private void requireNewDirectory() {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory,
                entry -> !entry.getFileName().toString().equals(".lock"))) {
            if (entries.iterator().hasNext()) {
                throw StorageJson.invalid(currentFile, "CURRENT is missing from a non-empty data directory");
            }
        } catch (NoSuchFileException absent) {
            // The directory has not been created yet.
        } catch (IOException | SecurityException | DirectoryIteratorException error) {
            throw new StorageException("Cannot inspect storage directory: " + directory, error);
        }
    }

    private static void requireDirectory(Path path, String reason) {
        if (attributes(path).filter(BasicFileAttributes::isDirectory).isEmpty()) {
            throw StorageJson.invalid(path, reason);
        }
    }

    private static Optional<BasicFileAttributes> attributes(Path path) {
        try {
            return Optional.of(Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS));
        } catch (NoSuchFileException absent) {
            return Optional.empty();
        } catch (IOException | SecurityException error) {
            throw new StorageException("Cannot inspect storage path: " + path, error);
        }
    }

    private void publish(UUID current, UUID previous) {
        ObjectNode document = StorageJson.newDocument().put("currentGeneration", current.toString());
        if (previous == null) {
            document.putNull("previousGeneration");
        } else {
            document.put("previousGeneration", previous.toString());
        }
        beforeWrite.accept(currentFile);
        StorageJson.writeDocument(currentFile, document);
    }

    private record Pointer(UUID current, UUID previous) {
    }
}

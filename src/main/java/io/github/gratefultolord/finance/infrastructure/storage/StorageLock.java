package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import io.github.gratefultolord.finance.core.exception.StorageException;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/** Exclusive lock for a local data directory. Closing the channel releases its lock. */
public final class StorageLock implements AutoCloseable {
    // Some platforms release JVM-wide locks when any channel for the same file is closed.
    private static final Set<Path> OPEN_LOCKS = new HashSet<>();

    private final FileChannel channel;
    private final Path file;

    private StorageLock(FileChannel channel, Path file) {
        this.channel = channel;
        this.file = file;
    }

    public static StorageLock acquire(Path directory) {
        Objects.requireNonNull(directory, "directory must not be null");
        Path file;
        try {
            Files.createDirectories(directory);
            file = directory.toRealPath().resolve(".lock");
        } catch (IOException | SecurityException error) {
            throw new StorageException("Не удалось открыть директорию хранилища " + directory, error);
        }

        synchronized (OPEN_LOCKS) {
            if (!OPEN_LOCKS.add(file)) {
                throw alreadyLocked(directory);
            }
        }
        try {
            return open(file);
        } catch (StorageException error) {
            unregister(file);
            throw error;
        }
    }

    private static StorageLock open(Path file) {
        FileChannel channel;
        try {
            requireRegularFileIfPresent(file);
            channel = FileChannel.open(file, CREATE, WRITE, NOFOLLOW_LINKS);
        } catch (IOException | SecurityException error) {
            throw new StorageException("Не удалось открыть файл блокировки " + file, error);
        }

        StorageException failure;
        try {
            if (channel.tryLock() != null) {
                return new StorageLock(channel, file);
            }
            failure = alreadyLocked(file.getParent());
        } catch (OverlappingFileLockException error) {
            failure = alreadyLocked(file.getParent());
        } catch (IOException | SecurityException error) {
            failure = new StorageException("Не удалось заблокировать хранилище " + file.getParent(), error);
        }
        try {
            channel.close();
        } catch (IOException error) {
            failure.addSuppressed(error);
        }
        throw failure;
    }

    private static void requireRegularFileIfPresent(Path file) throws IOException {
        try {
            if (!Files.readAttributes(file, BasicFileAttributes.class, NOFOLLOW_LINKS).isRegularFile()) {
                throw new IOException("Lock path is not a regular file");
            }
        } catch (NoSuchFileException ignored) {
            // The first acquisition creates the lock file.
        }
    }

    @Override
    public void close() {
        if (!channel.isOpen()) {
            return;
        }
        try {
            channel.close();
        } catch (IOException error) {
            throw new StorageException("Не удалось освободить блокировку " + file, error);
        } finally {
            unregister(file);
        }
    }

    private static void unregister(Path file) {
        synchronized (OPEN_LOCKS) {
            OPEN_LOCKS.remove(file);
        }
    }

    private static StorageException alreadyLocked(Path directory) {
        return new StorageException("Хранилище уже используется: " + directory);
    }
}

package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.gratefultolord.finance.core.exception.StorageException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageLockTest {
    @TempDir
    Path directory;

    @Test
    void shouldExcludeAnotherLockOnSameDirectoryAndLeaveLockFile() {
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertTrue(assertThrows(StorageException.class, () -> StorageLock.acquire(directory.resolve(".")))
                    .getMessage().contains("уже используется"));
        }
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertTrue(Files.isRegularFile(directory.resolve(".lock")));
        }
    }

    @Test
    void shouldAllowIndependentDirectoryLocks() {
        try (StorageLock first = StorageLock.acquire(directory.resolve("one"));
                StorageLock second = StorageLock.acquire(directory.resolve("two"))) {
            assertTrue(Files.isRegularFile(directory.resolve("one/.lock")));
            assertTrue(Files.isRegularFile(directory.resolve("two/.lock")));
        }
    }

    @Test
    void shouldReleaseLockWhenProtectedOperationFails() {
        assertThrows(IllegalStateException.class, () -> {
            try (StorageLock lock = StorageLock.acquire(directory)) {
                throw new IllegalStateException("test failure");
            }
        });
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertTrue(Files.exists(directory.resolve(".lock")));
        }
    }

    @Test
    void shouldNotKeepFailedAcquisitionRegistered() throws IOException {
        Path lockFile = Files.createDirectory(directory.resolve(".lock"));
        StorageException failure = assertThrows(StorageException.class, () -> StorageLock.acquire(directory));
        assertEquals("Lock path is not a regular file", failure.getCause().getMessage());
        Files.delete(lockFile);
        try (StorageLock lock = StorageLock.acquire(directory)) {
            assertTrue(Files.isRegularFile(lockFile));
        }
    }
}

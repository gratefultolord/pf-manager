package io.github.gratefultolord.finance.infrastructure.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Consumer;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exposes the existing package-private fault checkpoint to the transfer integration test. */
public final class TransferSnapshotFault {
    private TransferSnapshotFault() {
    }

    public static JsonSnapshotStorage afterFirstWallet(Path directory, UUID first, UUID second, Consumer<Wallet> check) {
        return new JsonSnapshotStorage(directory, path -> {
            if (path.getFileName().toString().equals(second + ".json")) {
                Path firstFile = path.resolveSibling(first + ".json");
                assertTrue(Files.isRegularFile(firstFile));
                assertFalse(Files.exists(path));
                check.accept(new JsonWalletStorage(path.getParent()).load(first).orElseThrow());
                throw new StorageException("controlled failure after the first wallet");
            }
        });
    }
}

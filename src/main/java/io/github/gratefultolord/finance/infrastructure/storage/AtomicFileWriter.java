package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Objects;

import io.github.gratefultolord.finance.core.exception.StorageException;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

public final class AtomicFileWriter {
    private AtomicFileWriter() {
    }

    // The caller owns the prepared input stream.
    public static void write(Path file, InputStream contents) {
        Objects.requireNonNull(file, "file must not be null");
        Objects.requireNonNull(contents, "contents must not be null");
        Path target = file.toAbsolutePath();
        Path directory = target.getParent();
        if (directory == null) {
            throw new StorageException("Cannot write storage file at filesystem root: " + file);
        }

        Path temporary = null;
        try {
            Files.createDirectories(directory);
            temporary = createTemporaryFile(directory);
            try (FileChannel channel = FileChannel.open(temporary, WRITE)) {
                contents.transferTo(Channels.newOutputStream(channel));
                channel.force(true);
            }
            Files.move(temporary, target, ATOMIC_MOVE, REPLACE_EXISTING);
        } catch (IOException | SecurityException error) {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException | SecurityException cleanupError) {
                    error.addSuppressed(cleanupError);
                }
            }
            String message = error instanceof AtomicMoveNotSupportedException
                    ? "Atomic replacement is not supported for storage file: "
                    : "Cannot write storage file: ";
            throw new StorageException(message + file, error);
        }
    }

    private static Path createTemporaryFile(Path directory) throws IOException {
        if (Files.getFileStore(directory).supportsFileAttributeView(PosixFileAttributeView.class)) {
            return Files.createTempFile(directory, ".pf-manager-", ".tmp",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        return Files.createTempFile(directory, ".pf-manager-", ".tmp");
    }
}

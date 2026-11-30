package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.gratefultolord.finance.core.exception.StorageException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtomicFileWriterTest {
    @TempDir
    Path directory;

    @Test
    void shouldCreateParentDirectoriesAndStoreExactBytesWithPrivatePermissions() throws IOException {
        Path file = directory.resolve("parent/nested/data.json");
        byte[] content = "{\"name\":\"Еда\"}\n".getBytes(UTF_8);

        AtomicFileWriter.write(file, new ByteArrayInputStream(content));

        assertArrayEquals(content, Files.readAllBytes(file));
        if (Files.getFileStore(file).supportsFileAttributeView(PosixFileAttributeView.class)) {
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(file));
        }
        assertEquals(List.of(file), children(file.getParent()));
    }

    @Test
    void shouldReplaceExistingFileWithoutLeavingTemporaryFiles() throws IOException {
        Path file = Files.writeString(directory.resolve("data.json"), "previous contents");

        AtomicFileWriter.write(file, new ByteArrayInputStream("{}".getBytes(UTF_8)));

        assertEquals("{}", Files.readString(file));
        assertEquals(List.of(file), children(directory));
    }

    @Test
    void shouldKeepOldFileAndRemoveTemporaryFileWhenWritingFailsPartway() throws IOException {
        Path file = Files.writeString(directory.resolve("data.json"), "previous contents");
        IOException failure = new IOException("injected write failure");
        InputStream interrupted = new InputStream() {
            private boolean started;

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                if (started) {
                    throw failure;
                }
                started = true;
                buffer[offset] = '{';
                return 1;
            }

            @Override
            public int read() {
                throw new AssertionError("Expected bulk copy");
            }
        };

        StorageException error = assertThrows(StorageException.class, () -> AtomicFileWriter.write(file, interrupted));

        assertSame(failure, error.getCause());
        assertTrue(error.getMessage().contains(file.toString()));
        assertEquals("previous contents", Files.readString(file));
        assertEquals(List.of(file), children(directory));
    }

    @Test
    void shouldReportMoveFailureAndLeaveExistingDirectoryIntact() throws IOException {
        Path target = Files.createDirectory(directory.resolve("data.json"));
        Path existing = Files.writeString(target.resolve("keep.txt"), "keep");

        StorageException error = assertThrows(StorageException.class,
                () -> AtomicFileWriter.write(target, new ByteArrayInputStream(new byte[0])));

        assertInstanceOf(IOException.class, error.getCause());
        assertEquals("keep", Files.readString(existing));
        assertEquals(List.of(target), children(directory));
    }

    @Test
    void shouldReportFailureToCreateParentDirectory() throws IOException {
        Path existing = Files.writeString(directory.resolve("parent"), "keep");
        Path target = existing.resolve("data.json");

        StorageException error = assertThrows(StorageException.class,
                () -> AtomicFileWriter.write(target, new ByteArrayInputStream(new byte[0])));

        assertInstanceOf(IOException.class, error.getCause());
        assertEquals("keep", Files.readString(existing));
    }

    private static List<Path> children(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            return files.toList();
        }
    }
}

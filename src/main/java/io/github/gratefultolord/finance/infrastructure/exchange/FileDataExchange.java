package io.github.gratefultolord.finance.infrastructure.exchange;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;

import io.github.gratefultolord.finance.application.dto.FinancialReport;
import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.infrastructure.storage.AtomicFileWriter;
import io.github.gratefultolord.finance.infrastructure.storage.JsonWalletExchange;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public final class FileDataExchange implements DataExchangeFiles {
    private final Path dataDirectory;

    public FileDataExchange(Path dataDirectory) {
        this.dataDirectory = Objects.requireNonNull(dataDirectory).toAbsolutePath();
    }

    @Override
    public Wallet readWallet(Path file, Format format) {
        try {
            if (!Files.readAttributes(file, BasicFileAttributes.class).isRegularFile()) {
                throw new DataExchangeException("Файл импорта должен быть обычным файлом.");
            }
            return switch (format) {
                case JSON -> JsonWalletExchange.read(file).orElseThrow(FileDataExchange::missingImport);
                case CSV -> WalletCsv.decode(readText(file));
            };
        } catch (NoSuchFileException error) {
            throw missingImport();
        } catch (CharacterCodingException error) {
            throw new DataExchangeException("Файл импорта имеет некорректную кодировку UTF-8.");
        } catch (IOException | SecurityException error) {
            throw new DataExchangeException("Не удалось прочитать файл импорта.");
        } catch (StorageException error) {
            throw new DataExchangeException("Ошибка чтения или проверки JSON: " + error.getMessage());
        }
    }

    @Override
    public void validateStorable(Wallet wallet, Path source) {
        try {
            JsonWalletExchange.validateStorable(source, wallet);
        } catch (StorageException error) {
            throw new DataExchangeException("Импортируемый кошелёк нельзя сохранить: " + error.getMessage());
        }
    }

    @Override
    public boolean outputExists(Path file) {
        return existingRegularFile(outputPath(file));
    }

    @Override
    public void writeWallet(Path file, Format format, Wallet wallet, boolean replace) {
        Path target = writableTarget(file, replace);
        byte[] bytes;
        try {
            bytes = switch (format) {
                case JSON -> JsonWalletExchange.encode(target, wallet);
                case CSV -> {
                    JsonWalletExchange.validateStorable(target, wallet);
                    yield utf8(WalletCsv.encode(wallet));
                }
            };
        } catch (StorageException error) {
            throw new DataExchangeException("Не удалось подготовить файл экспорта: " + error.getMessage());
        }
        write(writableTarget(file, replace), bytes);
    }

    @Override
    public void writeReport(Path file, FinancialReport report, boolean replace) {
        writableTarget(file, replace);
        byte[] bytes = utf8(ReportText.render(report));
        write(writableTarget(file, replace), bytes);
    }

    private static String readText(Path path) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(JsonWalletExchange.MAX_FILE_BYTES + 1);
            requireSize(bytes);
            return UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        }
    }

    private static byte[] utf8(String text) {
        try {
            ByteBuffer encoded = UTF_8.newEncoder().encode(CharBuffer.wrap(text));
            byte[] result = new byte[encoded.remaining()];
            encoded.get(result);
            return result;
        } catch (CharacterCodingException error) {
            throw new DataExchangeException("Не удалось представить данные в UTF-8.");
        }
    }

    private static void write(Path file, byte[] bytes) {
        requireSize(bytes);
        try {
            AtomicFileWriter.write(file, new ByteArrayInputStream(bytes));
        } catch (StorageException error) {
            throw new DataExchangeException("Не удалось записать файл: " + error.getMessage());
        }
    }

    private Path writableTarget(Path file, boolean replace) {
        Path target = outputPath(file);
        if (existingRegularFile(target) && !replace) {
            throw new DataExchangeException("Файл уже существует. Подтвердите перезапись.");
        }
        return target;
    }

    private Path outputPath(Path file) {
        Path absolute = file.toAbsolutePath();
        try {
            if (absolute.normalize().startsWith(dataDirectory.normalize())) {
                throw protectedPath();
            }
            Path target = resolveExisting(absolute);
            if (isInside(target, resolveExisting(dataDirectory))
                    || isInside(target, resolveExisting(dataDirectory.resolve("generations")))) {
                throw protectedPath();
            }
            return target;
        } catch (IOException | SecurityException error) {
            throw new DataExchangeException("Не удалось проверить путь назначения.");
        }
    }

    private static boolean isInside(Path target, Path root) throws IOException {
        if (target.startsWith(root)) {
            return true;
        }
        if (Files.notExists(root)) {
            return false;
        }
        // Directory identity also covers alternate spellings on case-insensitive file systems.
        for (Path ancestor = target; ancestor != null; ancestor = ancestor.getParent()) {
            try {
                if (Files.isSameFile(ancestor, root)) {
                    return true;
                }
            } catch (NoSuchFileException absent) {
                // A new output file can have parents that do not exist yet.
            }
        }
        return false;
    }

    private static Path resolveExisting(Path absolute) throws IOException {
        Path resolved = absolute.getRoot();
        for (Path part : absolute) {
            Path candidate = resolved.resolve(part);
            try {
                Files.readAttributes(candidate, BasicFileAttributes.class, NOFOLLOW_LINKS);
            } catch (NoSuchFileException absent) {
                resolved = candidate.normalize();
                continue;
            }
            resolved = candidate.toRealPath();
        }
        return resolved;
    }

    private static boolean existingRegularFile(Path path) {
        try {
            if (!Files.readAttributes(path, BasicFileAttributes.class).isRegularFile()) {
                throw new DataExchangeException("Путь назначения должен указывать на обычный файл.");
            }
            return true;
        } catch (NoSuchFileException absent) {
            return false;
        } catch (IOException | SecurityException error) {
            throw new DataExchangeException("Не удалось проверить файл назначения.");
        }
    }

    private static void requireSize(byte[] bytes) {
        if (bytes.length > JsonWalletExchange.MAX_FILE_BYTES) {
            throw new DataExchangeException("Размер файла превышает 16 МиБ.");
        }
    }

    private static DataExchangeException protectedPath() {
        return new DataExchangeException("Запись во внутреннее хранилище запрещена.");
    }

    private static DataExchangeException missingImport() {
        return new DataExchangeException("Файл импорта не найден.");
    }
}

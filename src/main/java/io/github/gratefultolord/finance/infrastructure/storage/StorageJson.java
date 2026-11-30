package io.github.gratefultolord.finance.infrastructure.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import io.github.gratefultolord.finance.core.exception.StorageException;

import static java.nio.charset.StandardCharsets.UTF_8;

final class StorageJson {
    private static final int SCHEMA_VERSION = 1;
    static final int MAX_DOCUMENT_BYTES = 16 * 1024 * 1024;
    private static final int MAX_NUMBER_LENGTH = 10_000;
    private static final int MAX_STRING_LENGTH = 1024 * 1024;
    private static final int MAX_ABSOLUTE_SCALE = 10_000;
    private static final int MAX_DEPTH = 16;
    private static final JsonMapper MAPPER = JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(StreamReadConstraints.builder()
                            .maxNumberLength(MAX_NUMBER_LENGTH)
                            .maxStringLength(MAX_STRING_LENGTH)
                            .maxNestingDepth(MAX_DEPTH)
                            .build())
                    .build())
            .addModule(new JavaTimeModule())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private StorageJson() {
    }

    static ObjectNode newDocument() {
        return MAPPER.createObjectNode().put("schemaVersion", SCHEMA_VERSION);
    }

    static Optional<JsonNode> readDocument(Path file) {
        String content;
        try {
            if (!Files.readAttributes(file, BasicFileAttributes.class).isRegularFile()) {
                throw new IOException("Storage path is not a regular file");
            }
            try (InputStream input = Files.newInputStream(file)) {
                byte[] bytes = input.readNBytes(MAX_DOCUMENT_BYTES + 1);
                requireDocumentSize(file, bytes);
                content = UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            }
        } catch (NoSuchFileException error) {
            return Optional.empty();
        } catch (CharacterCodingException error) {
            throw invalid(file, "invalid UTF-8");
        } catch (IOException | SecurityException error) {
            throw new StorageException("Cannot read storage file: " + file, error);
        }

        return Optional.of(parseDocument(content, file));
    }

    private static JsonNode parseDocument(String content, Path file) {
        JsonNode document;
        try {
            document = MAPPER.readTree(content);
        } catch (JsonProcessingException error) {
            // Jackson's original message and cause may contain values from the document.
            JsonLocation location = error.getLocation();
            String position = location == null ? "" : " at line " + location.getLineNr()
                    + ", column " + location.getColumnNr();
            throw invalid(file, "invalid JSON" + position);
        } catch (NumberFormatException error) {
            // Jackson can propagate an unchecked decimal parser error containing the original token.
            throw invalid(file, "invalid JSON number");
        }
        if (document == null || !document.isObject()) {
            throw invalid(file, "expected a JSON object");
        }
        JsonNode version = document.get("schemaVersion");
        if (version == null || !version.isIntegralNumber()) {
            throw invalid(file, "schemaVersion must be an integer");
        }
        if (!version.canConvertToInt() || version.intValue() != SCHEMA_VERSION) {
            throw new StorageException("Unsupported schema version in storage file: " + file);
        }
        return document;
    }

    static void writeDocument(Path file, ObjectNode document) {
        AtomicFileWriter.write(file, new ByteArrayInputStream(encodeDocument(file, document)));
    }

    static byte[] encodeDocument(Path file, ObjectNode document) {
        byte[] content;
        try {
            content = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(document);
        } catch (JsonProcessingException error) {
            throw new StorageException("Cannot serialize storage file: " + file);
        }
        requireDocumentSize(file, content);
        // Reject values the configured reader could not restore before replacing a file.
        parseDocument(new String(content, UTF_8), file);
        return content;
    }

    private static void requireDocumentSize(Path file, byte[] bytes) {
        if (bytes.length > MAX_DOCUMENT_BYTES) {
            throw invalid(file, "document exceeds " + MAX_DOCUMENT_BYTES + " UTF-8 bytes");
        }
    }

    static void requireFields(JsonNode node, Path file, String... required) {
        requireShape(node, file, required);
        for (String field : required) {
            if (node.get(field).isNull()) {
                throw invalid(file, "missing or null field " + field);
            }
        }
    }

    static void requireShape(JsonNode node, Path file, String... required) {
        if (!node.isObject()) {
            throw invalid(file, "expected a JSON object");
        }
        for (String field : required) {
            if (!node.has(field)) {
                throw invalid(file, "missing or null field " + field);
            }
        }
        if (node.size() != required.length) {
            throw invalid(file, "unexpected JSON field");
        }
    }

    static JsonNode array(JsonNode object, String field, Path file) {
        JsonNode value = object.get(field);
        if (!value.isArray()) {
            throw invalid(file, field + " must be an array");
        }
        return value;
    }

    static String text(JsonNode object, String field, Path file) {
        JsonNode value = object.get(field);
        if (value == null || !value.isTextual()) {
            throw invalid(file, field + " must be a string");
        }
        return value.textValue();
    }

    static UUID uuid(JsonNode object, String field, Path file) {
        String value = text(object, field, file);
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // UUID parsing errors can quote the original field value.
        }
        throw invalid(file, field + " must be a valid UUID");
    }

    static BigDecimal decimal(JsonNode object, String field, Path file) {
        JsonNode value = object.get(field);
        if (!value.isIntegralNumber() && !value.isBigDecimal()) {
            throw invalid(file, field + " must be a JSON number");
        }
        return checkedAmount(value.decimalValue(), file);
    }

    static BigDecimal checkedAmount(BigDecimal amount, Path file) {
        if (amount.scale() < -MAX_ABSOLUTE_SCALE || amount.scale() > MAX_ABSOLUTE_SCALE) {
            throw invalid(file, "monetary scale is outside the supported range");
        }
        return amount;
    }

    static StorageException invalid(Path file, String reason) {
        return new StorageException("Invalid storage data in " + file + ": " + reason);
    }

    static StorageException domainViolation(Path file, String reason) {
        return new StorageException("Domain invariant violation in " + file + ": " + reason);
    }
}

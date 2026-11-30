package io.github.gratefultolord.finance.core.model;

import java.util.Objects;
import java.util.UUID;

public final class Category {
    private final UUID id;
    private String name;
    private final TransactionType type;

    public Category(UUID id, String name, TransactionType type) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.name = normalizeName(name);
        this.type = Objects.requireNonNull(type, "type must not be null");
    }

    public static Category create(String name, TransactionType type) {
        return new Category(UUID.randomUUID(), name, type);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public TransactionType getType() {
        return type;
    }

    public void rename(String name) {
        this.name = normalizeName(name);
    }

    private static String normalizeName(String name) {
        String normalizedName = Objects.requireNonNull(name, "name must not be null").strip();
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        return normalizedName;
    }
}

package io.github.gratefultolord.finance.application.dto;

import java.util.Objects;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.TransactionType;

public record CategoryDto(UUID id, String name, TransactionType type) {
    public CategoryDto {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(type, "type must not be null");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
    }

    public static CategoryDto fromCategory(Category category) {
        Objects.requireNonNull(category, "category must not be null");
        return new CategoryDto(category.getId(), category.getName(), category.getType());
    }
}

package io.github.gratefultolord.finance.application.dto;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.TransactionType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CategoryDtoTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String NAME = "Еда";
    private static final TransactionType TYPE = TransactionType.EXPENSE;

    @Test
    void shouldCreateDtoWithoutNormalizingName() {
        String name = "  Еда  ";

        CategoryDto dto = new CategoryDto(ID, name, TYPE);

        assertEquals(ID, dto.id());
        assertEquals(name, dto.name());
        assertEquals(TYPE, dto.type());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () -> new CategoryDto(null, NAME, TYPE));
    }

    @Test
    void shouldRejectNullName() {
        assertThrows(NullPointerException.class, () -> new CategoryDto(ID, null, TYPE));
    }

    @Test
    void shouldRejectNullType() {
        assertThrows(NullPointerException.class, () -> new CategoryDto(ID, NAME, null));
    }

    @Test
    void shouldRejectEmptyName() {
        assertThrows(IllegalArgumentException.class, () -> new CategoryDto(ID, "", TYPE));
    }

    @Test
    void shouldRejectWhitespaceOnlyName() {
        assertThrows(IllegalArgumentException.class, () -> new CategoryDto(ID, " \t\n ", TYPE));
    }

    @Test
    void shouldConvertCategoryToDto() {
        Category category = new Category(ID, "  Еда  ", TYPE);

        assertEquals(new CategoryDto(ID, NAME, TYPE), CategoryDto.fromCategory(category));
    }

    @Test
    void shouldRejectNullCategory() {
        assertThrows(NullPointerException.class, () -> CategoryDto.fromCategory(null));
    }

    @Test
    void shouldKeepDtoUnchangedAfterCategoryRename() {
        Category category = new Category(ID, NAME, TYPE);
        CategoryDto before = CategoryDto.fromCategory(category);

        category.rename("Продукты");

        assertEquals(new CategoryDto(ID, NAME, TYPE), before);
        assertEquals(new CategoryDto(ID, "Продукты", TYPE), CategoryDto.fromCategory(category));
    }
}

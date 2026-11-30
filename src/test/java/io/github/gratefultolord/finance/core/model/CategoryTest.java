package io.github.gratefultolord.finance.core.model;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CategoryTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String NAME = "Еда";
    private static final TransactionType TYPE = TransactionType.EXPENSE;

    @Test
    void shouldCreateCategoryWithValidFields() {
        Category category = new Category(ID, NAME, TYPE);

        assertEquals(ID, category.getId());
        assertEquals(NAME, category.getName());
        assertEquals(TYPE, category.getType());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () -> new Category(null, NAME, TYPE));
    }

    @Test
    void shouldRejectNullName() {
        assertThrows(NullPointerException.class, () -> new Category(ID, null, TYPE));
    }

    @Test
    void shouldRejectEmptyName() {
        assertThrows(IllegalArgumentException.class, () -> new Category(ID, "", TYPE));
    }

    @Test
    void shouldRejectBlankName() {
        assertThrows(IllegalArgumentException.class, () -> new Category(ID, "   ", TYPE));
    }

    @Test
    void shouldRejectNullType() {
        assertThrows(NullPointerException.class, () -> new Category(ID, NAME, null));
    }

    @Test
    void shouldStripWhitespaceFromName() {
        Category category = new Category(ID, "\t  Коммунальные услуги  \n", TYPE);

        assertEquals("Коммунальные услуги", category.getName());
    }

    @Test
    void shouldRenameCategory() {
        Category category = new Category(ID, NAME, TYPE);

        category.rename("  Кафе и рестораны  ");

        assertEquals("Кафе и рестораны", category.getName());
        assertEquals(ID, category.getId());
        assertEquals(TYPE, category.getType());
    }

    @Test
    void shouldRejectInvalidNameWhenRenaming() {
        Category category = new Category(ID, NAME, TYPE);

        assertThrows(NullPointerException.class, () -> category.rename(null));
        assertThrows(IllegalArgumentException.class, () -> category.rename(""));
        assertThrows(IllegalArgumentException.class, () -> category.rename("   "));
    }

    @Test
    void shouldPreserveNameAfterFailedRename() {
        Category category = new Category(ID, NAME, TYPE);

        assertThrows(IllegalArgumentException.class, () -> category.rename("   "));

        assertEquals(NAME, category.getName());
    }

    @Test
    void shouldCreateCategoryUsingFactoryMethod() {
        Category category = Category.create(NAME, TYPE);
        Category anotherCategory = Category.create(NAME, TYPE);

        assertNotNull(category.getId());
        assertNotEquals(category.getId(), anotherCategory.getId());
        assertEquals(NAME, category.getName());
        assertEquals(TYPE, category.getType());
    }
}

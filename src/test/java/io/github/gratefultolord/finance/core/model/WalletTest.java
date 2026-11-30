package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID OTHER_CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final String CATEGORY_NAME = "Еда";

    @Test
    void shouldCreateWalletWithValidId() {
        Wallet wallet = new Wallet(ID);

        assertEquals(ID, wallet.getId());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () -> new Wallet(null));
    }

    @Test
    void shouldCreateWalletUsingFactoryMethod() {
        Wallet wallet = Wallet.create();
        Wallet anotherWallet = Wallet.create();

        assertNotNull(wallet.getId());
        assertNotNull(anotherWallet.getId());
        assertNotEquals(wallet.getId(), anotherWallet.getId());
    }

    @Test
    void shouldInitializeEmptyTransactions() {
        Wallet wallet = new Wallet(ID);

        assertTrue(wallet.getTransactions().isEmpty());
    }

    @Test
    void shouldInitializeEmptyCategories() {
        Wallet wallet = new Wallet(ID);

        assertTrue(wallet.getCategories().isEmpty());
    }

    @Test
    void shouldInitializeEmptyBudgets() {
        Wallet wallet = new Wallet(ID);

        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldReturnUnmodifiableTransactions() {
        Wallet wallet = new Wallet(ID);
        Transaction transaction = Transaction.create(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);

        assertThrows(UnsupportedOperationException.class, () -> wallet.getTransactions().add(transaction));
    }

    @Test
    void shouldReturnUnmodifiableCategories() {
        Wallet wallet = new Wallet(ID);
        Category category = new Category(CATEGORY_ID, "Еда", TransactionType.EXPENSE);

        assertThrows(UnsupportedOperationException.class, () -> wallet.getCategories().put(CATEGORY_ID, category));
    }

    @Test
    void shouldReturnUnmodifiableBudgets() {
        Wallet wallet = new Wallet(ID);
        Budget budget = new Budget(CATEGORY_ID, BigDecimal.TEN);

        assertThrows(UnsupportedOperationException.class, () -> wallet.getBudgets().put(CATEGORY_ID, budget));
    }

    @Test
    void shouldCreateCategory() {
        Wallet wallet = new Wallet(ID);

        Category category = wallet.createCategory("  Еда  ", TransactionType.EXPENSE);

        assertNotNull(category.getId());
        assertEquals(CATEGORY_NAME, category.getName());
        assertEquals(TransactionType.EXPENSE, category.getType());
        Category stored = wallet.getCategories().get(category.getId());
        assertNotNull(stored);
        assertEquals(category.getId(), stored.getId());
        assertEquals(CATEGORY_NAME, stored.getName());
        assertEquals(TransactionType.EXPENSE, stored.getType());
    }

    @Test
    void shouldAddExistingCategoryWithOriginalId() {
        Wallet wallet = new Wallet(ID);
        Category category = new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.addCategory(category);

        Category stored = wallet.getCategories().get(CATEGORY_ID);
        assertNotNull(stored);
        assertEquals(CATEGORY_ID, stored.getId());
        assertEquals(CATEGORY_NAME, stored.getName());
        assertEquals(TransactionType.EXPENSE, stored.getType());
    }

    @Test
    void shouldRejectNullCategory() {
        Wallet wallet = new Wallet(ID);

        assertThrows(NullPointerException.class, () -> wallet.addCategory(null));
        assertTrue(wallet.getCategories().isEmpty());
    }

    @Test
    void shouldRejectDuplicateCategoryId() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Category duplicate = new Category(CATEGORY_ID, "Такси", TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> wallet.addCategory(duplicate));

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(CATEGORY_ID).orElseThrow().getName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Еда", "еДА", "  Еда  "})
    void shouldRejectDuplicateCategoryName(String name) {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Category duplicate = new Category(OTHER_CATEGORY_ID, name, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> wallet.addCategory(duplicate));

        assertEquals(1, wallet.getCategories().size());
        assertTrue(wallet.findCategoryById(OTHER_CATEGORY_ID).isEmpty());
    }

    @Test
    void shouldRejectDuplicateCategoryNameAcrossTypes() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class,
                () -> wallet.createCategory(CATEGORY_NAME, TransactionType.INCOME));

        assertEquals(1, wallet.getCategories().size());
        assertEquals(TransactionType.EXPENSE, wallet.findCategoryById(category.getId()).orElseThrow().getType());
    }

    @Test
    void shouldFindCategoryById() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));

        Category found = wallet.findCategoryById(CATEGORY_ID).orElseThrow();

        assertEquals(CATEGORY_ID, found.getId());
        assertEquals(CATEGORY_NAME, found.getName());
        assertEquals(TransactionType.EXPENSE, found.getType());
    }

    @Test
    void shouldReturnEmptyForUnknownCategoryId() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));

        assertTrue(wallet.findCategoryById(OTHER_CATEGORY_ID).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Еда", "еДА", "  Еда  ", "\t еДА  "})
    void shouldFindCategoryByName(String name) {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));

        Category found = wallet.findCategoryByName(name).orElseThrow();

        assertEquals(CATEGORY_ID, found.getId());
        assertEquals(CATEGORY_NAME, found.getName());
        assertEquals(TransactionType.EXPENSE, found.getType());
    }

    @Test
    void shouldReturnEmptyForUnknownCategoryName() {
        Wallet wallet = new Wallet(ID);
        wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        assertTrue(wallet.findCategoryByName("Такси").isEmpty());
    }

    @Test
    void shouldRejectNullCategorySearchArguments() {
        Wallet wallet = new Wallet(ID);

        assertThrows(NullPointerException.class, () -> wallet.findCategoryById(null));
        assertThrows(NullPointerException.class, () -> wallet.findCategoryByName(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  \t  "})
    void shouldRejectBlankCategoryNameWhenSearching(String name) {
        Wallet wallet = new Wallet(ID);

        assertThrows(IllegalArgumentException.class, () -> wallet.findCategoryByName(name));
    }

    @Test
    void shouldRenameCategory() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.renameCategory(category.getId(), "  Продукты  ");

        Category renamed = wallet.findCategoryByName("Продукты").orElseThrow();
        assertEquals(category.getId(), renamed.getId());
        assertEquals("Продукты", renamed.getName());
        assertEquals(TransactionType.EXPENSE, renamed.getType());
        assertTrue(wallet.findCategoryByName(CATEGORY_NAME).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Еда", "ЕДА"})
    void shouldRenameCategoryToItsOwnName(String name) {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.renameCategory(category.getId(), name);

        assertEquals(name, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }

    @Test
    void shouldRejectTakenCategoryNameAndPreserveState() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);
        Category taxi = wallet.createCategory("Такси", TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> wallet.renameCategory(category.getId(), "  тАКСИ  "));

        assertEquals(category.getId(), wallet.findCategoryByName(CATEGORY_NAME).orElseThrow().getId());
        assertEquals(taxi.getId(), wallet.findCategoryByName("Такси").orElseThrow().getId());
        assertEquals(2, wallet.getCategories().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  \t  "})
    void shouldRejectBlankCategoryNameWhenRenaming(String name) {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> wallet.renameCategory(category.getId(), name));

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }

    @Test
    void shouldRejectNullCategoryNameWhenRenaming() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        assertThrows(NullPointerException.class, () -> wallet.renameCategory(category.getId(), null));

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }

    @Test
    void shouldRejectUnknownCategoryIdWhenRenaming() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));

        assertThrows(IllegalArgumentException.class, () -> wallet.renameCategory(OTHER_CATEGORY_ID, "Продукты"));

        assertEquals(1, wallet.getCategories().size());
        assertEquals(CATEGORY_NAME, wallet.findCategoryById(CATEGORY_ID).orElseThrow().getName());
    }

    @Test
    void shouldStoreCopyOfAddedCategory() {
        Wallet wallet = new Wallet(ID);
        Category category = new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE);
        wallet.addCategory(category);

        category.rename("Продукты");

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(CATEGORY_ID).orElseThrow().getName());
    }

    @Test
    void shouldReturnDetachedCategoryWhenCreating() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        category.rename("Продукты");

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }

    @Test
    void shouldReturnCategoryCopiesInMap() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.getCategories().get(category.getId()).rename("Продукты");

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }

    @Test
    void shouldReturnCategoryCopyWhenFindingById() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.findCategoryById(category.getId()).orElseThrow().rename("Продукты");

        assertEquals(CATEGORY_NAME, wallet.getCategories().get(category.getId()).getName());
    }

    @Test
    void shouldReturnCategoryCopyWhenFindingByName() {
        Wallet wallet = new Wallet(ID);
        Category category = wallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE);

        wallet.findCategoryByName(CATEGORY_NAME).orElseThrow().rename("Продукты");

        assertEquals(CATEGORY_NAME, wallet.findCategoryById(category.getId()).orElseThrow().getName());
    }
}

package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID OTHER_CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID TRANSACTION_ID = UUID.fromString("00000000-0000-4000-8000-000000000005");
    private static final UUID OTHER_TRANSACTION_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");
    private static final String CATEGORY_NAME = "Еда";
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 30, 12, 0);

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

    @Test
    void shouldCreateIncomeTransaction() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, "Зарплата", TransactionType.INCOME));
        BigDecimal amount = new BigDecimal("60000.00");

        Transaction transaction = wallet.createTransaction(amount, TransactionType.INCOME, CATEGORY_ID);

        assertEquals(amount, transaction.getAmount());
        assertEquals(TransactionType.INCOME, transaction.getType());
        assertEquals(CATEGORY_ID, transaction.getCategoryId());
        assertEquals(List.of(transaction), wallet.getTransactions());
    }

    @Test
    void shouldCreateExpenseTransaction() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        BigDecimal amount = new BigDecimal("500.00");

        Transaction transaction = wallet.createTransaction(amount, TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(amount, transaction.getAmount());
        assertEquals(TransactionType.EXPENSE, transaction.getType());
        assertEquals(CATEGORY_ID, transaction.getCategoryId());
        assertEquals(List.of(transaction), wallet.getTransactions());
    }

    @Test
    void shouldAddExistingTransaction() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction transaction = Transaction.create(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        wallet.addTransaction(transaction);

        List<Transaction> transactions = wallet.getTransactions();
        assertEquals(1, transactions.size());
        assertSame(transaction, transactions.getFirst());
    }

    @Test
    void shouldPreserveTransactionIdAndCreatedAt() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction transaction = new Transaction(
                TRANSACTION_ID, BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID, CREATED_AT);

        wallet.addTransaction(transaction);

        Transaction stored = wallet.getTransactions().getFirst();
        assertEquals(TRANSACTION_ID, stored.getId());
        assertEquals(CREATED_AT, stored.getCreatedAt());
    }

    @Test
    void shouldPreserveTransactionInsertionOrder() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction later = new Transaction(
                TRANSACTION_ID, BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID, CREATED_AT);
        Transaction earlier = new Transaction(
                OTHER_TRANSACTION_ID, BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID, CREATED_AT.minusDays(1));

        wallet.addTransaction(later);
        wallet.addTransaction(earlier);

        assertEquals(List.of(later, earlier), wallet.getTransactions());
    }

    @Test
    void shouldRejectNullTransaction() {
        Wallet wallet = new Wallet(ID);

        assertThrows(NullPointerException.class, () -> wallet.addTransaction(null));
    }

    @Test
    void shouldRejectDuplicateTransactionId() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction original = new Transaction(
                TRANSACTION_ID, BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID, CREATED_AT);
        Transaction duplicate = new Transaction(
                TRANSACTION_ID, BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID, CREATED_AT.plusMinutes(1));
        wallet.addTransaction(original);

        assertThrows(IllegalArgumentException.class, () -> wallet.addTransaction(duplicate));
    }

    @Test
    void shouldRejectUnknownCategory() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction transaction = Transaction.create(BigDecimal.TEN, TransactionType.EXPENSE, OTHER_CATEGORY_ID);

        assertThrows(IllegalArgumentException.class, () -> wallet.addTransaction(transaction));
    }

    @Test
    void shouldRejectExpenseInIncomeCategory() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, "Зарплата", TransactionType.INCOME));

        assertThrows(IllegalArgumentException.class,
                () -> wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID));
    }

    @Test
    void shouldRejectIncomeInExpenseCategory() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction transaction = Transaction.create(BigDecimal.TEN, TransactionType.INCOME, CATEGORY_ID);

        assertThrows(IllegalArgumentException.class, () -> wallet.addTransaction(transaction));
    }

    @Test
    void shouldPreserveTransactionsAfterFailedAddition() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction existing = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);
        Transaction invalid = Transaction.create(BigDecimal.TEN, TransactionType.EXPENSE, OTHER_CATEGORY_ID);

        assertThrows(IllegalArgumentException.class, () -> wallet.addTransaction(invalid));

        assertEquals(List.of(existing), wallet.getTransactions());
    }

    @Test
    void shouldPreserveTransactionCategoryAfterCategoryRename() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction transaction = wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        wallet.renameCategory(CATEGORY_ID, "Продукты");

        Transaction stored = wallet.getTransactions().getFirst();
        assertSame(transaction, stored);
        assertEquals(CATEGORY_ID, stored.getCategoryId());
        assertEquals("Продукты", wallet.findCategoryById(stored.getCategoryId()).orElseThrow().getName());
    }

    @Test
    void shouldReturnUnmodifiableNonEmptyTransactionList() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction existing = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);
        Transaction another = Transaction.create(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);
        List<Transaction> transactions = wallet.getTransactions();

        assertThrows(UnsupportedOperationException.class, () -> transactions.add(another));
        assertThrows(UnsupportedOperationException.class, () -> transactions.remove(existing));
        assertEquals(List.of(existing), wallet.getTransactions());
    }

    @Test
    void shouldReturnTransactionListSnapshot() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        Transaction first = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);
        List<Transaction> snapshot = wallet.getTransactions();

        Transaction second = wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(List.of(first), snapshot);
        assertEquals(List.of(first, second), wallet.getTransactions());
    }

    @Test
    void shouldReturnZeroTotalIncomeForEmptyWallet() {
        Wallet wallet = new Wallet(ID);

        assertMoneyEquals(BigDecimal.ZERO, wallet.getTotalIncome());
    }

    @Test
    void shouldReturnZeroTotalExpensesForEmptyWallet() {
        Wallet wallet = new Wallet(ID);

        assertMoneyEquals(BigDecimal.ZERO, wallet.getTotalExpenses());
    }

    @Test
    void shouldReturnZeroBalanceForEmptyWallet() {
        Wallet wallet = new Wallet(ID);

        assertMoneyEquals(BigDecimal.ZERO, wallet.getBalance());
    }

    @Test
    void shouldCalculateTotalIncome() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "3000", "2000");

        assertMoneyEquals(new BigDecimal("5000"), wallet.getTotalIncome());
    }

    @Test
    void shouldCalculateTotalExpenses() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "300", "200");

        assertMoneyEquals(new BigDecimal("500"), wallet.getTotalExpenses());
    }

    @Test
    void shouldExcludeExpensesFromTotalIncome() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "500");

        assertMoneyEquals(new BigDecimal("5000"), wallet.getTotalIncome());
    }

    @Test
    void shouldExcludeIncomeFromTotalExpenses() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "500");

        assertMoneyEquals(new BigDecimal("500"), wallet.getTotalExpenses());
    }

    @Test
    void shouldCalculateTotalsAcrossMultipleCategories() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "60000");
        addTransactions(wallet, "Премия", TransactionType.INCOME, "3000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "800");
        addTransactions(wallet, "Такси", TransactionType.EXPENSE, "1500");
        addTransactions(wallet, "Развлечения", TransactionType.EXPENSE, "3000");
        addTransactions(wallet, "Коммунальные услуги", TransactionType.EXPENSE, "3000");

        assertMoneyEquals(new BigDecimal("63000"), wallet.getTotalIncome());
        assertMoneyEquals(new BigDecimal("8300"), wallet.getTotalExpenses());
        assertMoneyEquals(new BigDecimal("54700"), wallet.getBalance());
    }

    @Test
    void shouldCalculatePositiveBalance() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "3000");

        assertMoneyEquals(new BigDecimal("2000"), wallet.getBalance());
    }

    @Test
    void shouldCalculateNegativeBalance() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "7000");

        assertMoneyEquals(new BigDecimal("-2000"), wallet.getBalance());
    }

    @Test
    void shouldCalculateZeroBalance() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000.00");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "5000");

        assertMoneyEquals(BigDecimal.ZERO, wallet.getBalance());
    }

    @Test
    void shouldCalculateBalanceWithOnlyIncome() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");

        assertMoneyEquals(BigDecimal.ZERO, wallet.getTotalExpenses());
        assertMoneyEquals(new BigDecimal("5000"), wallet.getBalance());
    }

    @Test
    void shouldCalculateBalanceWithOnlyExpenses() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "500");

        assertMoneyEquals(BigDecimal.ZERO, wallet.getTotalIncome());
        assertMoneyEquals(new BigDecimal("-500"), wallet.getBalance());
    }

    @Test
    void shouldReflectNewTransactionsInBalance() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        BigDecimal initialBalance = wallet.getBalance();

        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "500");

        assertMoneyEquals(new BigDecimal("5000"), initialBalance);
        assertMoneyEquals(new BigDecimal("4500"), wallet.getBalance());
    }

    @Test
    void shouldCalculateDecimalAmountsPrecisely() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "0.1", "0.2");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "0.1", "0.2");

        assertMoneyEquals(new BigDecimal("0.3"), wallet.getTotalIncome());
        assertMoneyEquals(new BigDecimal("0.3"), wallet.getTotalExpenses());
        assertMoneyEquals(BigDecimal.ZERO, wallet.getBalance());
    }

    @Test
    void shouldCalculateAmountsWithDifferentScales() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "500", "0.005");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "100.00", "0.0001");

        assertMoneyEquals(new BigDecimal("500.0050"), wallet.getTotalIncome());
        assertMoneyEquals(new BigDecimal("100.0001"), wallet.getTotalExpenses());
        assertMoneyEquals(new BigDecimal("400.0049"), wallet.getBalance());
    }

    @Test
    void shouldSetNewBudget() {
        Wallet wallet = walletWithExpenseCategory();
        BigDecimal limit = new BigDecimal("4000.00");

        wallet.setBudget(CATEGORY_ID, limit);

        Map<UUID, Budget> budgets = wallet.getBudgets();
        assertEquals(1, budgets.size());
        Budget budget = budgets.get(CATEGORY_ID);
        assertNotNull(budget);
        assertEquals(CATEGORY_ID, budget.getCategoryId());
        assertMoneyEquals(limit, budget.getLimit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"5000.00", "2000.00"})
    void shouldUpdateExistingBudgetWithoutCreatingAnother(String newLimit) {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000.00"));
        BigDecimal limit = new BigDecimal(newLimit);

        wallet.setBudget(CATEGORY_ID, limit);

        assertEquals(1, wallet.getBudgets().size());
        assertMoneyEquals(limit, wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow().getLimit());
    }

    @Test
    void shouldKeepBudgetsForDifferentCategoriesIndependent() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.addCategory(new Category(OTHER_CATEGORY_ID, "Такси", TransactionType.EXPENSE));
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);
        wallet.setBudget(OTHER_CATEGORY_ID, BigDecimal.ONE);

        wallet.setBudget(CATEGORY_ID, new BigDecimal("20"));

        Map<UUID, Budget> budgets = wallet.getBudgets();
        assertEquals(2, budgets.size());
        assertMoneyEquals(new BigDecimal("20"), budgets.get(CATEGORY_ID).getLimit());
        assertMoneyEquals(BigDecimal.ONE, budgets.get(OTHER_CATEGORY_ID).getLimit());
    }

    @Test
    void shouldRejectNullCategoryIdForBudgetOperations() {
        Wallet wallet = walletWithExpenseCategory();

        assertThrows(NullPointerException.class, () -> wallet.setBudget(null, BigDecimal.TEN));
        assertThrows(NullPointerException.class, () -> wallet.findBudgetByCategoryId(null));
        assertThrows(NullPointerException.class, () -> wallet.getSpentAmount(null));
        assertThrows(NullPointerException.class, () -> wallet.getRemainingBudget(null));
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectNullBudgetLimitAndPreserveState() {
        Wallet wallet = walletWithExpenseCategory();

        assertThrows(NullPointerException.class, () -> wallet.setBudget(CATEGORY_ID, null));
        assertTrue(wallet.findBudgetByCategoryId(CATEGORY_ID).isEmpty());

        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);

        assertThrows(NullPointerException.class, () -> wallet.setBudget(CATEGORY_ID, null));
        assertMoneyEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow().getLimit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.01", "-100.00"})
    void shouldRejectNonPositiveBudgetLimitAndPreserveState(String value) {
        Wallet wallet = walletWithExpenseCategory();
        BigDecimal invalidLimit = new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> wallet.setBudget(CATEGORY_ID, invalidLimit));
        assertTrue(wallet.findBudgetByCategoryId(CATEGORY_ID).isEmpty());

        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);

        assertThrows(IllegalArgumentException.class, () -> wallet.setBudget(CATEGORY_ID, invalidLimit));
        assertMoneyEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow().getLimit());
    }

    @Test
    void shouldRejectUnknownCategoryForBudgetOperations() {
        Wallet wallet = walletWithExpenseCategory();

        assertThrows(IllegalArgumentException.class, () -> wallet.setBudget(OTHER_CATEGORY_ID, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> wallet.findBudgetByCategoryId(OTHER_CATEGORY_ID));
        assertThrows(IllegalArgumentException.class, () -> wallet.getSpentAmount(OTHER_CATEGORY_ID));
        assertThrows(IllegalArgumentException.class, () -> wallet.getRemainingBudget(OTHER_CATEGORY_ID));
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectIncomeCategoryForBudgetOperations() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.addCategory(new Category(OTHER_CATEGORY_ID, "Зарплата", TransactionType.INCOME));
        wallet.createTransaction(BigDecimal.TEN, TransactionType.INCOME, OTHER_CATEGORY_ID);

        assertThrows(IllegalArgumentException.class, () -> wallet.setBudget(OTHER_CATEGORY_ID, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> wallet.findBudgetByCategoryId(OTHER_CATEGORY_ID));
        assertThrows(IllegalArgumentException.class, () -> wallet.getSpentAmount(OTHER_CATEGORY_ID));
        assertThrows(IllegalArgumentException.class, () -> wallet.getRemainingBudget(OTHER_CATEGORY_ID));
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldFindExistingBudgetByCategoryId() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);

        Budget budget = wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow();

        assertEquals(CATEGORY_ID, budget.getCategoryId());
        assertMoneyEquals(BigDecimal.TEN, budget.getLimit());
    }

    @Test
    void shouldReturnEmptyWhenCategoryHasNoBudget() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.addCategory(new Category(OTHER_CATEGORY_ID, "Такси", TransactionType.EXPENSE));
        wallet.setBudget(OTHER_CATEGORY_ID, BigDecimal.TEN);

        assertTrue(wallet.findBudgetByCategoryId(CATEGORY_ID).isEmpty());
    }

    @Test
    void shouldReturnBudgetCopyWhenFindingByCategoryId() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);
        Budget budget = wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow();

        budget.updateLimit(BigDecimal.ONE);

        assertMoneyEquals(BigDecimal.TEN, wallet.getBudgets().get(CATEGORY_ID).getLimit());
    }

    @Test
    void shouldReturnBudgetCopiesInMap() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);
        Budget budget = wallet.getBudgets().get(CATEGORY_ID);

        budget.updateLimit(BigDecimal.ONE);

        assertMoneyEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow().getLimit());
    }

    @Test
    void shouldReturnUnmodifiableNonEmptyBudgetMap() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.addCategory(new Category(OTHER_CATEGORY_ID, "Такси", TransactionType.EXPENSE));
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);
        Map<UUID, Budget> budgets = wallet.getBudgets();
        Budget anotherBudget = new Budget(OTHER_CATEGORY_ID, BigDecimal.ONE);

        assertThrows(UnsupportedOperationException.class, () -> budgets.remove(CATEGORY_ID));
        assertThrows(UnsupportedOperationException.class, () -> budgets.put(OTHER_CATEGORY_ID, anotherBudget));
        assertEquals(1, wallet.getBudgets().size());
        assertMoneyEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(CATEGORY_ID).orElseThrow().getLimit());
    }

    @Test
    void shouldReturnZeroSpentAmountWhenCategoryHasNoTransactions() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);

        assertMoneyEquals(BigDecimal.ZERO, wallet.getSpentAmount(CATEGORY_ID));
    }

    @Test
    void shouldSumOnlyExpensesOfRequestedCategory() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(new BigDecimal("300.10"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("500.20"), TransactionType.EXPENSE, CATEGORY_ID);
        addTransactions(wallet, "Такси", TransactionType.EXPENSE, "1500");
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "60000");

        assertMoneyEquals(new BigDecimal("800.30"), wallet.getSpentAmount(CATEGORY_ID));
    }

    @Test
    void shouldCalculateSpentAmountWithoutBudget() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(new BigDecimal("300.50"), TransactionType.EXPENSE, CATEGORY_ID);

        assertTrue(wallet.findBudgetByCategoryId(CATEGORY_ID).isEmpty());
        assertMoneyEquals(new BigDecimal("300.50"), wallet.getSpentAmount(CATEGORY_ID));
    }

    @ParameterizedTest
    @CsvSource({"4000, 800, 3200", "4000, 4000, 0", "4000, 4500, -500"})
    void shouldCalculateRemainingBudget(String limit, String spent, String remaining) {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(new BigDecimal(spent), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.setBudget(CATEGORY_ID, new BigDecimal(limit));

        assertMoneyEquals(new BigDecimal(remaining), wallet.getRemainingBudget(CATEGORY_ID));
    }

    @Test
    void shouldRejectRemainingBudgetRequestWhenBudgetIsNotSet() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);

        assertThrows(IllegalStateException.class, () -> wallet.getRemainingBudget(CATEGORY_ID));
    }

    @Test
    void shouldReflectNewTransactionsInRemainingBudget() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(new BigDecimal("300"), TransactionType.EXPENSE, CATEGORY_ID);
        BigDecimal initialRemaining = wallet.getRemainingBudget(CATEGORY_ID);

        wallet.createTransaction(new BigDecimal("500"), TransactionType.EXPENSE, CATEGORY_ID);

        assertMoneyEquals(new BigDecimal("3700"), initialRemaining);
        assertMoneyEquals(new BigDecimal("3200"), wallet.getRemainingBudget(CATEGORY_ID));
    }

    @Test
    void shouldReflectUpdatedLimitInRemainingBudget() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);
        BigDecimal initialRemaining = wallet.getRemainingBudget(CATEGORY_ID);

        wallet.setBudget(CATEGORY_ID, new BigDecimal("500"));

        assertMoneyEquals(new BigDecimal("3200"), initialRemaining);
        assertMoneyEquals(new BigDecimal("-300"), wallet.getRemainingBudget(CATEGORY_ID));
    }

    @Test
    void shouldAllowTransactionThatExceedsBudget() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        Transaction first = wallet.createTransaction(new BigDecimal("3000"), TransactionType.EXPENSE, CATEGORY_ID);

        Transaction second = wallet.createTransaction(new BigDecimal("1500"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(List.of(first, second), wallet.getTransactions());
        assertMoneyEquals(new BigDecimal("4500"), wallet.getSpentAmount(CATEGORY_ID));
        assertMoneyEquals(new BigDecimal("-500"), wallet.getRemainingBudget(CATEGORY_ID));
    }

    @Test
    void shouldPreserveBudgetAfterCategoryRename() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, BigDecimal.TEN);
        wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);

        wallet.renameCategory(CATEGORY_ID, "Продукты");

        UUID renamedCategoryId = wallet.findCategoryByName("Продукты").orElseThrow().getId();
        assertEquals(CATEGORY_ID, renamedCategoryId);
        Budget budget = wallet.findBudgetByCategoryId(renamedCategoryId).orElseThrow();
        assertEquals(CATEGORY_ID, budget.getCategoryId());
        assertMoneyEquals(BigDecimal.TEN, budget.getLimit());
        assertMoneyEquals(new BigDecimal("9"), wallet.getRemainingBudget(renamedCategoryId));
    }

    @Test
    void shouldKeepWalletsIndependent() {
        Wallet firstWallet = Wallet.create();
        Wallet secondWallet = Wallet.create();
        UUID firstCategoryId = firstWallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE).getId();
        UUID secondCategoryId = secondWallet.createCategory(CATEGORY_NAME, TransactionType.EXPENSE).getId();
        BigDecimal secondLimit = new BigDecimal("20");
        firstWallet.setBudget(firstCategoryId, BigDecimal.TEN);
        secondWallet.setBudget(secondCategoryId, secondLimit);
        secondWallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, secondCategoryId);
        BigDecimal secondBalance = secondWallet.getBalance();

        firstWallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, firstCategoryId);
        firstWallet.setBudget(firstCategoryId, new BigDecimal("30"));
        firstWallet.renameCategory(firstCategoryId, "Продукты");

        assertMoneyEquals(new BigDecimal("-10"), firstWallet.getBalance());
        assertMoneyEquals(BigDecimal.ONE.negate(), secondBalance);
        assertMoneyEquals(secondBalance, secondWallet.getBalance());
        assertEquals(1, firstWallet.getBudgets().size());
        assertEquals(1, secondWallet.getBudgets().size());
        assertMoneyEquals(new BigDecimal("30"), firstWallet.findBudgetByCategoryId(firstCategoryId).orElseThrow().getLimit());
        assertMoneyEquals(secondLimit, secondWallet.findBudgetByCategoryId(secondCategoryId).orElseThrow().getLimit());
        assertEquals(firstCategoryId, firstWallet.findCategoryByName("Продукты").orElseThrow().getId());
        assertEquals(secondCategoryId, secondWallet.findCategoryByName(CATEGORY_NAME).orElseThrow().getId());
        assertTrue(secondWallet.findCategoryByName("Продукты").isEmpty());
    }

    @Test
    void shouldReturnZeroTransactionTotalsForEmptyWallet() {
        Wallet wallet = new Wallet(ID);

        TransactionTotals totals = wallet.getTransactionTotals();

        assertEquals(new TransactionTotals(BigDecimal.ZERO, BigDecimal.ZERO), totals);
        assertEquals(BigDecimal.ZERO, totals.balance());
    }

    @Test
    void shouldCalculateTransactionTotalsForMixedHistory() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "60000", "3000");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "800");
        addTransactions(wallet, "Транспорт", TransactionType.EXPENSE, "7500");

        TransactionTotals totals = wallet.getTransactionTotals();

        assertEquals(new TransactionTotals(new BigDecimal("63000"), new BigDecimal("8300")), totals);
        assertMoneyEquals(new BigDecimal("54700"), totals.balance());
    }

    @Test
    void shouldMatchExistingFinancialMethods() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "0.10", "0.2");
        addTransactions(wallet, CATEGORY_NAME, TransactionType.EXPENSE, "1.0001");

        TransactionTotals totals = wallet.getTransactionTotals();

        assertMoneyEquals(wallet.getTotalIncome(), totals.totalIncome());
        assertMoneyEquals(wallet.getTotalExpenses(), totals.totalExpenses());
        assertMoneyEquals(wallet.getBalance(), totals.balance());
    }

    @Test
    void shouldReflectNewTransactionInTotals() {
        Wallet wallet = walletWithExpenseCategory();
        assertMoneyEquals(BigDecimal.ZERO, wallet.getTransactionTotals().totalExpenses());

        wallet.createTransaction(new BigDecimal("0.0001"), TransactionType.EXPENSE, CATEGORY_ID);

        TransactionTotals totals = wallet.getTransactionTotals();
        assertMoneyEquals(new BigDecimal("0.0001"), totals.totalExpenses());
        assertMoneyEquals(new BigDecimal("-0.0001"), totals.balance());
    }

    @Test
    void shouldKeepPreviouslyReturnedTotalsUnchanged() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);
        TransactionTotals before = wallet.getTransactionTotals();

        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(new TransactionTotals(BigDecimal.ZERO, BigDecimal.ONE), before);
        assertEquals(new TransactionTotals(BigDecimal.ZERO, new BigDecimal("11")), wallet.getTransactionTotals());
    }

    @Test
    void shouldKeepTotalsWhenOnlyCategoriesAndBudgetLimitsChange() {
        Wallet wallet = walletWithExpenseCategory();
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "5000");
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);
        TransactionTotals before = wallet.getTransactionTotals();

        wallet.createCategory("Транспорт", TransactionType.EXPENSE);
        wallet.renameCategory(CATEGORY_ID, "Продукты");
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.setBudget(CATEGORY_ID, new BigDecimal("500"));

        assertEquals(new TransactionTotals(new BigDecimal("5000"), new BigDecimal("800")), before);
        assertEquals(before, wallet.getTransactionTotals());
    }

    @Test
    void shouldReturnEmptyGroupedExpensesForEmptyWallet() {
        assertEquals(Map.of(), new Wallet(ID).getSpentAmountsByCategory());
    }

    @Test
    void shouldReturnEmptyGroupedExpensesForIncomeOnly() {
        Wallet wallet = new Wallet(ID);
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "60000", "3000");

        assertEquals(Map.of(), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldReturnExpenseForSingleCategory() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("800")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldCombineMultipleExpensesOfSameCategory() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("1200"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("2000")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldSumExpensesOfDifferentCategoriesIndependently() {
        Wallet wallet = walletWithExpenseCategory();
        UUID transportId = wallet.createCategory("Транспорт", TransactionType.EXPENSE).getId();
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("1500"), TransactionType.EXPENSE, transportId);
        wallet.createTransaction(new BigDecimal("1200"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("2000"), transportId, new BigDecimal("1500")),
                wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldExcludeIncomeFromGroupedExpenses() {
        Wallet wallet = walletWithExpenseCategory();
        addTransactions(wallet, "Зарплата", TransactionType.INCOME, "60000");
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("800")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldIncludeGroupedExpensesForCategoryWithoutBudget() {
        Wallet wallet = walletWithExpenseCategory();
        UUID transportId = wallet.createCategory("Транспорт", TransactionType.EXPENSE).getId();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, transportId);

        assertEquals(Map.of(CATEGORY_ID, BigDecimal.ONE, transportId, BigDecimal.TEN),
                wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldOmitCategoriesWithoutTransactionsFromGroupedExpenses() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        UUID transportId = wallet.createCategory("Транспорт", TransactionType.EXPENSE).getId();
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, transportId);

        assertEquals(Map.of(transportId, BigDecimal.TEN), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldGroupFractionalExpensesWithoutRounding() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(new BigDecimal("0.1"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("0.2"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("0.0001"), TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("0.3001")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldMatchIndividualSpentAmounts() {
        Wallet wallet = walletWithExpenseCategory();
        UUID transportId = wallet.createCategory("Транспорт", TransactionType.EXPENSE).getId();
        wallet.createTransaction(new BigDecimal("2.50"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("1.5"), TransactionType.EXPENSE, CATEGORY_ID);
        wallet.createTransaction(new BigDecimal("3.005"), TransactionType.EXPENSE, transportId);

        assertEquals(Map.of(CATEGORY_ID, wallet.getSpentAmount(CATEGORY_ID),
                transportId, wallet.getSpentAmount(transportId)), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldReflectNewExpenseInGroupedAmounts() {
        Wallet wallet = walletWithExpenseCategory();
        assertEquals(Map.of(), wallet.getSpentAmountsByCategory());

        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, BigDecimal.TEN), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldKeepPreviouslyReturnedGroupedExpensesUnchanged() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);
        Map<UUID, BigDecimal> before = wallet.getSpentAmountsByCategory();

        wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, CATEGORY_ID);

        assertEquals(Map.of(CATEGORY_ID, BigDecimal.TEN), before);
        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("11")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldReturnUnmodifiableGroupedExpenses() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);
        Map<UUID, BigDecimal> expenses = wallet.getSpentAmountsByCategory();

        assertThrows(UnsupportedOperationException.class, () -> expenses.put(CATEGORY_ID, BigDecimal.ONE));
        assertThrows(UnsupportedOperationException.class, () -> expenses.remove(CATEGORY_ID));
        assertEquals(Map.of(CATEGORY_ID, BigDecimal.TEN), expenses);
    }

    @Test
    void shouldPreserveGroupedExpensesAfterCategoryRename() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, CATEGORY_ID);

        wallet.renameCategory(CATEGORY_ID, "Продукты");

        assertEquals(Map.of(CATEGORY_ID, BigDecimal.TEN), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldKeepGroupedExpensesWhenBudgetLimitChanges() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.setBudget(CATEGORY_ID, new BigDecimal("4000"));
        wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, CATEGORY_ID);

        wallet.setBudget(CATEGORY_ID, new BigDecimal("500"));

        assertEquals(Map.of(CATEGORY_ID, new BigDecimal("800")), wallet.getSpentAmountsByCategory());
    }

    @Test
    void shouldMatchIndividualSpentAmountScaleForScientificNotation() {
        Wallet wallet = walletWithExpenseCategory();
        wallet.createTransaction(new BigDecimal("1E+3"), TransactionType.EXPENSE, CATEGORY_ID);

        BigDecimal groupedAmount = wallet.getSpentAmountsByCategory().get(CATEGORY_ID);

        assertEquals(new BigDecimal("1000"), groupedAmount);
        assertEquals(wallet.getSpentAmount(CATEGORY_ID), groupedAmount);
    }

    private static Wallet walletWithExpenseCategory() {
        Wallet wallet = new Wallet(ID);
        wallet.addCategory(new Category(CATEGORY_ID, CATEGORY_NAME, TransactionType.EXPENSE));
        return wallet;
    }

    private static void addTransactions(Wallet wallet, String categoryName, TransactionType type, String... amounts) {
        Category category = wallet.createCategory(categoryName, type);
        for (String amount : amounts) {
            wallet.createTransaction(new BigDecimal(amount), type, category.getId());
        }
    }

    private static void assertMoneyEquals(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual), () -> "Expected amount " + expected + " but was " + actual);
    }
}

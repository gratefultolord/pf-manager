package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class Wallet {
    private final UUID id;
    private List<Transaction> transactions = new ArrayList<>();
    private Map<UUID, Category> categories = new HashMap<>();
    private Map<UUID, Budget> budgets = new HashMap<>();

    public Wallet(UUID id) {
        this.id = Objects.requireNonNull(id, "id must not be null");
    }

    public static Wallet create() {
        return new Wallet(UUID.randomUUID());
    }

    public UUID getId() {
        return id;
    }

    public List<Transaction> getTransactions() {
        return List.copyOf(transactions);
    }

    public Map<UUID, Category> getCategories() {
        Map<UUID, Category> copies = new HashMap<>();
        categories.forEach((key, category) -> copies.put(key, copyCategory(category)));
        return Map.copyOf(copies);
    }

    public Map<UUID, Budget> getBudgets() {
        Map<UUID, Budget> copies = new HashMap<>();
        budgets.forEach((key, budget) -> copies.put(key, copyBudget(budget)));
        return Map.copyOf(copies);
    }

    /** Replaces the contents with copies from a valid wallet while preserving this wallet's identity. */
    public void replaceContentsFrom(Wallet source) {
        applyContents(copyContents(source));
    }

    /** Prepares both replacement copies before changing either wallet in the single-threaded application. */
    public static void replaceBothContents(Wallet first, Wallet firstSource, Wallet second, Wallet secondSource) {
        if (first.getId().equals(second.getId())
                || !first.getId().equals(firstSource.getId())
                || !second.getId().equals(secondSource.getId())) {
            throw new IllegalArgumentException("distinct wallets must match their prepared copies");
        }

        Contents firstContents = copyContents(firstSource);
        Contents secondContents = copyContents(secondSource);
        first.applyContents(firstContents);
        second.applyContents(secondContents);
    }

    private static Contents copyContents(Wallet source) {
        Objects.requireNonNull(source, "source must not be null");
        return new Contents(new ArrayList<>(source.transactions), new HashMap<>(source.getCategories()),
                new HashMap<>(source.getBudgets()));
    }

    private void applyContents(Contents contents) {
        transactions = contents.transactions();
        categories = contents.categories();
        budgets = contents.budgets();
    }

    private record Contents(List<Transaction> transactions, Map<UUID, Category> categories, Map<UUID, Budget> budgets) { }

    public Category createCategory(String name, TransactionType type) {
        Category category = Category.create(name, type);
        addCategory(category);
        return category;
    }

    public void addCategory(Category category) {
        Category copy = copyCategory(Objects.requireNonNull(category, "category must not be null"));
        UUID categoryId = copy.getId();
        if (categories.containsKey(categoryId)) {
            throw new IllegalArgumentException("category id already exists: " + categoryId);
        }
        requireUniqueCategoryName(copy.getName(), categoryId);
        categories.put(categoryId, copy);
    }

    public Optional<Category> findCategoryById(UUID categoryId) {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        return Optional.ofNullable(categories.get(categoryId)).map(Wallet::copyCategory);
    }

    public Optional<Category> findCategoryByName(String name) {
        return findStoredCategoryByName(Category.normalizeName(name)).map(Wallet::copyCategory);
    }

    public void renameCategory(UUID categoryId, String name) {
        Category renamed = copyCategory(requireCategory(categoryId));
        renamed.rename(name);
        requireUniqueCategoryName(renamed.getName(), categoryId);
        categories.put(categoryId, renamed);
    }

    public void addTransaction(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction must not be null");
        UUID transactionId = transaction.getId();
        boolean duplicateId = transactions.stream()
                .anyMatch(existing -> existing.getId().equals(transactionId));
        if (duplicateId) {
            throw new IllegalArgumentException("transaction id already exists: " + transactionId);
        }

        Category category = requireCategory(transaction.getCategoryId());
        if (transaction.getType() != category.getType()) {
            throw new IllegalArgumentException("transaction type must match category type: " + category.getType());
        }

        transactions.add(transaction);
    }

    public Transaction createTransaction(BigDecimal amount, TransactionType type, UUID categoryId) {
        Transaction transaction = Transaction.create(amount, type, categoryId);
        addTransaction(transaction);
        return transaction;
    }

    public BigDecimal getTotalIncome() {
        return sumTransactionsByType(TransactionType.INCOME);
    }

    public BigDecimal getTotalExpenses() {
        return sumTransactionsByType(TransactionType.EXPENSE);
    }

    public BigDecimal getBalance() {
        return getTransactionTotals().balance();
    }

    public TransactionTotals getTransactionTotals() {
        return TransactionTotals.fromTransactions(transactions);
    }

    public void setBudget(UUID categoryId, BigDecimal limit) {
        requireExpenseCategory(categoryId);
        Budget budget = budgets.get(categoryId);
        if (budget == null) {
            budgets.put(categoryId, new Budget(categoryId, limit));
        } else {
            budget.updateLimit(limit);
        }
    }

    public Optional<Budget> findBudgetByCategoryId(UUID categoryId) {
        requireExpenseCategory(categoryId);
        return Optional.ofNullable(budgets.get(categoryId)).map(Wallet::copyBudget);
    }

    public BigDecimal getSpentAmount(UUID categoryId) {
        requireExpenseCategory(categoryId);
        return sumExpensesByCategory(categoryId);
    }

    public Map<UUID, BigDecimal> getSpentAmountsByCategory() {
        Map<UUID, BigDecimal> spentAmounts = new HashMap<>();
        for (Transaction transaction : transactions) {
            if (transaction.getType() == TransactionType.EXPENSE) {
                UUID categoryId = transaction.getCategoryId();
                // Match the zero seed used by sumExpensesByCategory, including its scale.
                spentAmounts.putIfAbsent(categoryId, BigDecimal.ZERO);
                spentAmounts.merge(categoryId, transaction.getAmount(), BigDecimal::add);
            }
        }
        return Map.copyOf(spentAmounts);
    }

    public BigDecimal getRemainingBudget(UUID categoryId) {
        requireExpenseCategory(categoryId);
        Budget budget = budgets.get(categoryId);
        if (budget == null) {
            throw new IllegalStateException("budget not set for category: " + categoryId);
        }
        return budget.getLimit().subtract(sumExpensesByCategory(categoryId));
    }

    private Category requireCategory(UUID categoryId) {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Category category = categories.get(categoryId);
        if (category == null) {
            throw new IllegalArgumentException("category not found: " + categoryId);
        }
        return category;
    }

    private Category requireExpenseCategory(UUID categoryId) {
        Category category = requireCategory(categoryId);
        if (category.getType() != TransactionType.EXPENSE) {
            throw new IllegalArgumentException("category must have type EXPENSE: " + categoryId);
        }
        return category;
    }

    private BigDecimal sumExpensesByCategory(UUID categoryId) {
        return transactions.stream()
                .filter(transaction -> transaction.getCategoryId().equals(categoryId))
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumTransactionsByType(TransactionType type) {
        return transactions.stream()
                .filter(transaction -> transaction.getType() == type)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void requireUniqueCategoryName(String name, UUID categoryId) {
        Optional<Category> existing = findStoredCategoryByName(name);
        if (existing.isPresent() && !existing.get().getId().equals(categoryId)) {
            throw new IllegalArgumentException("category name already exists: " + name);
        }
    }

    private Optional<Category> findStoredCategoryByName(String name) {
        for (Category category : categories.values()) {
            if (category.getName().equalsIgnoreCase(name)) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }

    private static Category copyCategory(Category category) {
        return new Category(category.getId(), category.getName(), category.getType());
    }

    private static Budget copyBudget(Budget budget) {
        return new Budget(budget.getCategoryId(), budget.getLimit());
    }
}

package io.github.gratefultolord.finance.core.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class Wallet {
    private final UUID id;
    private final List<Transaction> transactions = new ArrayList<>();
    private final Map<UUID, Category> categories = new HashMap<>();
    private final Map<UUID, Budget> budgets = new HashMap<>();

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
        budgets.forEach((key, budget) -> copies.put(key,
                new Budget(budget.getCategoryId(), budget.getLimit())));
        return Map.copyOf(copies);
    }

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
        Category renamed = findCategoryById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("category not found: " + categoryId));
        renamed.rename(name);
        requireUniqueCategoryName(renamed.getName(), categoryId);
        categories.put(categoryId, renamed);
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
}

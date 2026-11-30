package io.github.gratefultolord.finance.application.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class CategoryService {
    private final UserSession session;

    public CategoryService(UserSession session) {
        this.session = Objects.requireNonNull(session, "session must not be null");
    }

    public CategoryDto createCategory(String name, TransactionType type) {
        return CategoryDto.fromCategory(requireWallet().createCategory(name, type));
    }

    public List<CategoryDto> getCategories() {
        return requireWallet().getCategories().values().stream()
                .map(CategoryDto::fromCategory)
                .sorted(Comparator.comparing(CategoryDto::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Optional<CategoryDto> findCategoryByName(String name) {
        return requireWallet().findCategoryByName(name).map(CategoryDto::fromCategory);
    }

    public CategoryDto renameCategory(String oldName, String newName) {
        Wallet wallet = requireWallet();
        UUID categoryId = wallet.findCategoryByName(oldName)
                .map(Category::getId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found: " + oldName));
        wallet.renameCategory(categoryId, newName);
        return CategoryDto.fromCategory(wallet.findCategoryById(categoryId).orElseThrow());
    }

    private Wallet requireWallet() {
        return session.requireCurrentUser().getWallet();
    }
}

package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.application.dto.BudgetDto;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class BudgetService {
    private final UserSession session;

    public BudgetService(UserSession session) {
        this.session = Objects.requireNonNull(session, "session must not be null");
    }

    public BudgetDto setBudget(String categoryName, BigDecimal limit) {
        Wallet wallet = requireWallet();
        UUID categoryId = requireCategoryId(wallet, categoryName);
        wallet.setBudget(categoryId, limit);
        return BudgetDto.fromBudget(wallet.findBudgetByCategoryId(categoryId).orElseThrow());
    }

    public Optional<BudgetDto> findBudgetByCategoryName(String categoryName) {
        Wallet wallet = requireWallet();
        UUID categoryId = requireCategoryId(wallet, categoryName);
        return wallet.findBudgetByCategoryId(categoryId).map(BudgetDto::fromBudget);
    }

    private Wallet requireWallet() {
        return session.requireCurrentUser().getWallet();
    }

    private UUID requireCategoryId(Wallet wallet, String categoryName) {
        return wallet.findCategoryByName(categoryName)
                .map(Category::getId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found: " + categoryName));
    }
}

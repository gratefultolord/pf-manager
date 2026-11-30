package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.application.dto.BudgetDto;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class BudgetService {
    private final UserSession session;
    private final WalletMutation mutation;

    public BudgetService(UserSession session) {
        this(session, WalletMutation.IN_MEMORY);
    }

    public BudgetService(UserSession session, WalletStorageValidator validator) {
        this(session, new WalletMutation(validator));
    }

    private BudgetService(UserSession session, WalletMutation mutation) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.mutation = mutation;
    }

    public BudgetDto setBudget(String categoryName, BigDecimal limit) {
        Wallet wallet = requireWallet();
        UUID categoryId = requireCategoryId(wallet, categoryName);
        return mutation.apply(wallet, candidate -> {
            candidate.setBudget(categoryId, limit);
            return BudgetDto.fromBudget(candidate.findBudgetByCategoryId(categoryId).orElseThrow());
        });
    }

    public Optional<BudgetDto> findBudgetByCategoryName(String categoryName) {
        Wallet wallet = requireWallet();
        UUID categoryId = requireCategoryId(wallet, categoryName);
        return wallet.findBudgetByCategoryId(categoryId).map(BudgetDto::fromBudget);
    }

    public Optional<BudgetSummary> findBudgetSummary(String categoryName) {
        Wallet wallet = requireWallet();
        UUID categoryId = requireCategoryId(wallet, categoryName);
        return wallet.findBudgetByCategoryId(categoryId)
                .map(budget -> buildSummary(wallet, budget, wallet.getSpentAmount(categoryId)));
    }

    public List<BudgetSummary> getBudgetSummaries() {
        Wallet wallet = requireWallet();
        Map<UUID, Budget> budgets = wallet.getBudgets();
        if (budgets.isEmpty()) {
            return List.of();
        }

        Map<UUID, BigDecimal> spentAmounts = wallet.getSpentAmountsByCategory();
        return budgets.values().stream()
                .map(budget -> buildSummary(wallet, budget,
                        spentAmounts.getOrDefault(budget.getCategoryId(), BigDecimal.ZERO)))
                .sorted(Comparator.comparing(BudgetSummary::categoryName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private BudgetSummary buildSummary(Wallet wallet, Budget budget, BigDecimal spent) {
        UUID categoryId = budget.getCategoryId();
        Category category = wallet.findCategoryById(categoryId)
                .orElseThrow(() -> new IllegalStateException("Budget category not found: " + categoryId));
        BigDecimal limit = budget.getLimit();
        return new BudgetSummary(categoryId, category.getName(), limit, spent, limit.subtract(spent));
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

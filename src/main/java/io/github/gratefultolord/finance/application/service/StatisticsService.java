package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import io.github.gratefultolord.finance.application.dto.CategoryStatistics;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class StatisticsService {
    private final UserSession session;

    public StatisticsService(UserSession session) {
        this.session = Objects.requireNonNull(session, "session must not be null");
    }

    public List<Transaction> getTransactions(TransactionFilter filter) {
        Wallet wallet = requireWallet();
        Objects.requireNonNull(filter, "filter must not be null");

        Set<String> categoryNames = filter.categoryNames();
        Set<UUID> categoryIds = resolveCategoryIds(wallet, categoryNames);
        boolean restrictCategories = !categoryNames.isEmpty();
        if (restrictCategories && categoryIds.isEmpty()) {
            return List.of();
        }

        return wallet.getTransactions().stream()
                .filter(transaction -> matchesDateRange(transaction, filter))
                .filter(transaction -> filter.type() == null || transaction.getType() == filter.type())
                .filter(transaction -> !restrictCategories || categoryIds.contains(transaction.getCategoryId()))
                .toList();
    }

    /** Summarizes income, expenses, and their difference for the selected transactions. */
    public FinanceSummary getSummary(TransactionFilter filter) {
        List<Transaction> transactions = getTransactions(filter);
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpenses = BigDecimal.ZERO;

        for (Transaction transaction : transactions) {
            switch (transaction.getType()) {
                case INCOME -> totalIncome = totalIncome.add(transaction.getAmount());
                case EXPENSE -> totalExpenses = totalExpenses.add(transaction.getAmount());
            }
        }

        return new FinanceSummary(totalIncome, totalExpenses, totalIncome.subtract(totalExpenses));
    }

    public List<CategoryStatistics> getCategoryStatistics(TransactionFilter filter) {
        Wallet wallet = requireWallet();
        Map<UUID, BigDecimal> totalsByCategoryId = new HashMap<>();
        for (Transaction transaction : getTransactions(filter)) {
            totalsByCategoryId.merge(transaction.getCategoryId(), transaction.getAmount(), BigDecimal::add);
        }

        return totalsByCategoryId.entrySet().stream()
                .map(entry -> {
                    UUID categoryId = entry.getKey();
                    Category category = wallet.findCategoryById(categoryId)
                            .orElseThrow(() -> new IllegalStateException("Transaction category not found: " + categoryId));
                    return new CategoryStatistics(categoryId, category.getName(), category.getType(), entry.getValue());
                })
                .sorted(Comparator.comparing(CategoryStatistics::categoryName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private Wallet requireWallet() {
        return session.requireCurrentUser().getWallet();
    }

    private Set<UUID> resolveCategoryIds(Wallet wallet, Set<String> categoryNames) {
        Set<UUID> categoryIds = new HashSet<>();
        for (String name : categoryNames) {
            wallet.findCategoryByName(name).ifPresent(category -> categoryIds.add(category.getId()));
        }
        return categoryIds;
    }

    private boolean matchesDateRange(Transaction transaction, TransactionFilter filter) {
        LocalDate date = transaction.getCreatedAt().toLocalDate();
        LocalDate from = filter.from();
        LocalDate to = filter.to();
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }
}

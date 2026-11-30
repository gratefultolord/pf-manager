package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record FinancialReport(TransactionFilter filter, FinanceSummary selection,
                              List<CategoryStatistics> categories, Set<String> missingCategories,
                              BigDecimal balance, List<BudgetSummary> budgets,
                              List<FinancialNotification> notifications) {
    public FinancialReport {
        Objects.requireNonNull(filter);
        Objects.requireNonNull(selection);
        categories = List.copyOf(categories);
        missingCategories = Set.copyOf(missingCategories);
        Objects.requireNonNull(balance);
        budgets = List.copyOf(budgets);
        notifications = List.copyOf(notifications);
    }
}

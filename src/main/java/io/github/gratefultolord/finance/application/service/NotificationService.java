package io.github.gratefultolord.finance.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;

public final class NotificationService {
    private final BudgetService budgetService;
    private final FinanceService financeService;

    /** Both services must use the same user session. */
    public NotificationService(BudgetService budgetService, FinanceService financeService) {
        this.budgetService = Objects.requireNonNull(budgetService, "budgetService must not be null");
        this.financeService = Objects.requireNonNull(financeService, "financeService must not be null");
    }

    public List<BudgetNotification> getBudgetNotifications() {
        return budgetService.getBudgetSummaries().stream()
                .map(BudgetNotification::fromSummary)
                .flatMap(Optional::stream)
                .toList();
    }

    public Optional<BalanceNotification> getBalanceNotification() {
        return BalanceNotification.fromSummary(financeService.getSummary());
    }

    public List<FinancialNotification> getNotifications() {
        List<FinancialNotification> notifications = new ArrayList<>(getBudgetNotifications());
        getBalanceNotification().ifPresent(notifications::add);
        return List.copyOf(notifications);
    }
}

package io.github.gratefultolord.finance.application.dto;

public sealed interface FinancialNotification
        permits BudgetNotification, BalanceNotification {
}

package io.github.gratefultolord.finance.cli;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;
import io.github.gratefultolord.finance.core.model.BalanceStatus;
import io.github.gratefultolord.finance.core.model.BudgetStatus;
import io.github.gratefultolord.finance.core.model.TransactionType;

public final class ConsoleFormatter {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", Locale.ROOT);

    private ConsoleFormatter() {
    }

    public static String formatAmount(BigDecimal amount) {
        return amount.setScale(Math.max(2, amount.scale())).toPlainString();
    }

    public static String formatDate(LocalDate date) {
        return DATE.format(date);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return DATE_TIME.format(dateTime);
    }

    public static String formatTransactionType(TransactionType type) {
        return switch (type) {
            case INCOME -> "Доход";
            case EXPENSE -> "Расход";
        };
    }

    public static String formatBudgetStatus(BudgetStatus status) {
        return switch (status) {
            case NORMAL -> "В пределах бюджета";
            case APPROACHING_LIMIT -> "Приближение к лимиту";
            case LIMIT_REACHED -> "Лимит исчерпан";
            case LIMIT_EXCEEDED -> "Лимит превышен";
        };
    }

    public static String formatBalanceStatus(BalanceStatus status) {
        return switch (status) {
            case POSITIVE -> "Положительный баланс";
            case ZERO -> "Нулевой баланс";
            case NEGATIVE -> "Отрицательный баланс";
        };
    }

    public static String formatNotification(FinancialNotification notification) {
        return switch (notification) {
            case BudgetNotification budget -> formatBudgetNotification(budget);
            case BalanceNotification balance ->
                    formatBalanceStatus(balance.status()) + ": " + formatAmount(balance.balance());
        };
    }

    private static String formatBudgetNotification(BudgetNotification budget) {
        BigDecimal remaining = budget.remaining();
        String amountLeft = remaining.signum() < 0
                ? "Превышение: " + formatAmount(remaining.negate())
                : "Остаток: " + formatAmount(remaining);
        return "Бюджет «%s»: %s. Лимит: %s. Потрачено: %s. %s".formatted(
                budget.categoryName(), formatBudgetStatus(budget.status()), formatAmount(budget.limit()),
                formatAmount(budget.spent()), amountLeft);
    }
}

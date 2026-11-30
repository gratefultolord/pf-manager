package io.github.gratefultolord.finance.cli;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.core.model.BalanceStatus;
import io.github.gratefultolord.finance.core.model.BudgetStatus;
import io.github.gratefultolord.finance.core.model.TransactionType;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConsoleFormatterTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @ParameterizedTest
    @CsvSource({
            "0, 0.00", "1250, 1250.00", "-12.3, -12.30", "1.2300, 1.2300",
            "0.0000000000000000000001, 0.0000000000000000000001",
            "1E+6, 1000000.00", "-2.50E-7, -0.000000250"
    })
    void shouldFormatAmountWithoutRoundingOrScientificNotation(String amount, String expected) {
        assertEquals(expected, ConsoleFormatter.formatAmount(new BigDecimal(amount)));
    }

    @Test
    void shouldFormatDateAndTimeWithPaddedFieldsAndSeconds() {
        LocalDate date = LocalDate.of(2024, 2, 9);
        LocalDateTime dateTime = date.atTime(3, 4, 5, 987654321);

        assertEquals("09.02.2024", ConsoleFormatter.formatDate(date));
        assertEquals("09.02.2024 03:04:05", ConsoleFormatter.formatDateTime(dateTime));
    }

    @ParameterizedTest
    @CsvSource({"INCOME, Доход", "EXPENSE, Расход"})
    void shouldFormatTransactionType(TransactionType type, String expected) {
        assertEquals(expected, ConsoleFormatter.formatTransactionType(type));
    }

    @ParameterizedTest
    @CsvSource({"NORMAL, В пределах бюджета", "APPROACHING_LIMIT, Приближение к лимиту",
            "LIMIT_REACHED, Лимит исчерпан", "LIMIT_EXCEEDED, Лимит превышен"})
    void shouldFormatBudgetStatus(BudgetStatus status, String expected) {
        assertEquals(expected, ConsoleFormatter.formatBudgetStatus(status));
    }

    @ParameterizedTest
    @CsvSource({"POSITIVE, Положительный баланс", "ZERO, Нулевой баланс", "NEGATIVE, Отрицательный баланс"})
    void shouldFormatBalanceStatus(BalanceStatus status, String expected) {
        assertEquals(expected, ConsoleFormatter.formatBalanceStatus(status));
    }

    @ParameterizedTest
    @CsvSource({
            "3200, APPROACHING_LIMIT, Приближение к лимиту, 3200.00, Остаток: 800.00",
            "4000, LIMIT_REACHED, Лимит исчерпан, 4000.00, Остаток: 0.00",
            "4000.000001, LIMIT_EXCEEDED, Лимит превышен, 4000.000001, Превышение: 0.000001"
    })
    void shouldFormatBudgetNotificationWithAllAmounts(String spent, BudgetStatus status, String label,
                                                      String formattedSpent, String lastAmount) {
        BudgetNotification notification = new BudgetNotification(CATEGORY_ID, "Еда", new BigDecimal("4000"),
                new BigDecimal(spent), status);

        assertEquals("Бюджет «Еда»: " + label + ". Лимит: 4000.00. Потрачено: " + formattedSpent + ". " + lastAmount,
                ConsoleFormatter.formatNotification(notification));
    }

    @ParameterizedTest
    @CsvSource({"0, ZERO, Нулевой баланс: 0.00", "-0.00010001, NEGATIVE, Отрицательный баланс: -0.00010001"})
    void shouldFormatBalanceNotificationWithExactAmount(String balance, BalanceStatus status, String expected) {
        BalanceNotification notification = new BalanceNotification(new BigDecimal(balance), status);

        assertEquals(expected, ConsoleFormatter.formatNotification(notification));
    }

    @Test
    void shouldRejectNullArguments() {
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatAmount(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatDate(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatDateTime(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatTransactionType(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatBudgetStatus(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatBalanceStatus(null)),
                () -> assertThrows(NullPointerException.class, () -> ConsoleFormatter.formatNotification(null)));
    }
}

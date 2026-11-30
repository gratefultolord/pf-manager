package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.gratefultolord.finance.core.model.BalanceStatus;

import static io.github.gratefultolord.finance.core.model.BalanceStatus.NEGATIVE;
import static io.github.gratefultolord.finance.core.model.BalanceStatus.ZERO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BalanceNotificationTest {
    @ParameterizedTest
    @CsvSource({"0, ZERO", "-50, NEGATIVE", "0.000, ZERO", "-0.0001000000000000000100, NEGATIVE"})
    void shouldCreateNotificationAndPreserveBalanceScale(String balance, BalanceStatus status) {
        BigDecimal amount = new BigDecimal(balance);
        BalanceNotification notification = new BalanceNotification(amount, status);

        assertEquals(amount, notification.balance());
        assertEquals(status, notification.status());
    }

    @Test
    void shouldRejectNullBalance() {
        assertThrows(NullPointerException.class, () -> new BalanceNotification(null, ZERO));
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(NullPointerException.class, () -> new BalanceNotification(BigDecimal.ZERO, null));
    }

    @ParameterizedTest
    @CsvSource({"-1, ZERO", "0, NEGATIVE", "-1, POSITIVE", "0, POSITIVE"})
    void shouldRejectInconsistentStatus(String balance, BalanceStatus status) {
        assertThrows(IllegalArgumentException.class, () -> new BalanceNotification(new BigDecimal(balance), status));
    }

    @ParameterizedTest
    @EnumSource(BalanceStatus.class)
    void shouldRejectPositiveBalanceForEveryStatus(BalanceStatus status) {
        assertThrows(IllegalArgumentException.class, () -> new BalanceNotification(BigDecimal.ONE, status));
    }

    @Test
    void shouldReturnEmptyForPositiveBalanceSummary() {
        FinanceSummary summary = new FinanceSummary(BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("9"));

        assertTrue(BalanceNotification.fromSummary(summary).isEmpty());
    }

    @Test
    void shouldCreateZeroBalanceNotificationFromSummary() {
        BigDecimal balance = new BigDecimal("0.000");
        FinanceSummary summary = new FinanceSummary(BigDecimal.TEN, BigDecimal.TEN, balance);

        assertEquals(new BalanceNotification(balance, ZERO), BalanceNotification.fromSummary(summary).orElseThrow());
    }

    @Test
    void shouldCreateNegativeBalanceNotificationFromSummary() {
        BigDecimal expenses = new BigDecimal("0.0001000000000000000100");
        BigDecimal balance = expenses.negate();
        FinanceSummary summary = new FinanceSummary(BigDecimal.ZERO, expenses, balance);

        assertEquals(new BalanceNotification(balance, NEGATIVE), BalanceNotification.fromSummary(summary).orElseThrow());
    }

    @Test
    void shouldRejectNullSummary() {
        assertThrows(NullPointerException.class, () -> BalanceNotification.fromSummary(null));
    }
}

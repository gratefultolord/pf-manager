package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.model.BudgetStatus;

import static io.github.gratefultolord.finance.core.model.BudgetStatus.APPROACHING_LIMIT;
import static io.github.gratefultolord.finance.core.model.BudgetStatus.NORMAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetNotificationTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String FOOD = "Еда";
    private static final BigDecimal LIMIT = new BigDecimal("4000");
    private static final BigDecimal SPENT = new BigDecimal("3200");

    @ParameterizedTest
    @CsvSource({
            "3200, APPROACHING_LIMIT, 800",
            "4000, LIMIT_REACHED, 0",
            "4500, LIMIT_EXCEEDED, -500"
    })
    void shouldCreateNotificationWithCalculatedRemaining(String spent, BudgetStatus status, String remaining) {
        BigDecimal amount = new BigDecimal(spent);
        BudgetNotification notification = new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, amount, status);

        assertEquals(CATEGORY_ID, notification.categoryId());
        assertEquals(FOOD, notification.categoryName());
        assertEquals(LIMIT, notification.limit());
        assertEquals(amount, notification.spent());
        assertEquals(status, notification.status());
        assertEquals(new BigDecimal(remaining), notification.remaining());
    }

    @Test
    void shouldRejectNullCategoryId() {
        assertThrows(NullPointerException.class,
                () -> new BudgetNotification(null, FOOD, LIMIT, SPENT, APPROACHING_LIMIT));
    }

    @Test
    void shouldRejectNullCategoryName() {
        assertThrows(NullPointerException.class,
                () -> new BudgetNotification(CATEGORY_ID, null, LIMIT, SPENT, APPROACHING_LIMIT));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" \t\u2003"})
    void shouldRejectBlankCategoryName(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new BudgetNotification(CATEGORY_ID, name, LIMIT, SPENT, APPROACHING_LIMIT));
    }

    @Test
    void shouldRejectNullLimit() {
        assertThrows(NullPointerException.class,
                () -> new BudgetNotification(CATEGORY_ID, FOOD, null, SPENT, APPROACHING_LIMIT));
    }

    @Test
    void shouldRejectNullSpent() {
        assertThrows(NullPointerException.class,
                () -> new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, null, APPROACHING_LIMIT));
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(NullPointerException.class, () -> new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, SPENT, null));
    }

    @ParameterizedTest
    @CsvSource({"0, 3200", "-1, 3200", "4000, -0.01"})
    void shouldRejectInvalidAmounts(String limit, String spent) {
        assertThrows(IllegalArgumentException.class, () -> new BudgetNotification(
                CATEGORY_ID, FOOD, new BigDecimal(limit), new BigDecimal(spent), APPROACHING_LIMIT));
    }

    @Test
    void shouldRejectNormalStatusEvenWhenItMatchesAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, BigDecimal.ZERO, NORMAL));
    }

    @ParameterizedTest
    @CsvSource({
            "3199.999999, APPROACHING_LIMIT",
            "4000, APPROACHING_LIMIT",
            "3200, LIMIT_REACHED",
            "4000, LIMIT_EXCEEDED",
            "4500, LIMIT_REACHED"
    })
    void shouldRejectStatusInconsistentWithAmounts(String spent, BudgetStatus status) {
        assertThrows(IllegalArgumentException.class,
                () -> new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, new BigDecimal(spent), status));
    }

    @Test
    void shouldPreserveFractionalAmountsAndScales() {
        BigDecimal limit = new BigDecimal("0.0300");
        BigDecimal spent = new BigDecimal("0.02400");
        BudgetNotification notification = new BudgetNotification(CATEGORY_ID, FOOD, limit, spent, APPROACHING_LIMIT);

        assertEquals(limit, notification.limit());
        assertEquals(spent, notification.spent());
        assertEquals(new BigDecimal("0.00600"), notification.remaining());
    }

    @Test
    void shouldPreserveOriginalCategoryName() {
        String name = "  ЕдА  ";
        BudgetNotification notification = new BudgetNotification(CATEGORY_ID, name, LIMIT, SPENT, APPROACHING_LIMIT);

        assertEquals(name, notification.categoryName());
    }

    @Test
    void shouldReturnEmptyForNormalBudgetSummary() {
        BigDecimal spent = new BigDecimal("3199.999999");
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, FOOD, LIMIT, spent, LIMIT.subtract(spent));

        assertTrue(BudgetNotification.fromSummary(summary).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"3200, APPROACHING_LIMIT", "4000, LIMIT_REACHED", "4000.000001, LIMIT_EXCEEDED"})
    void shouldCreateNotificationFromBudgetSummary(String spent, BudgetStatus status) {
        BigDecimal amount = new BigDecimal(spent);
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, FOOD, LIMIT, amount, LIMIT.subtract(amount));

        assertEquals(new BudgetNotification(CATEGORY_ID, FOOD, LIMIT, amount, status),
                BudgetNotification.fromSummary(summary).orElseThrow());
    }

    @Test
    void shouldRejectNullSummary() {
        assertThrows(NullPointerException.class, () -> BudgetNotification.fromSummary(null));
    }

    @Test
    void shouldPreserveSourceSummaryValuesAndScales() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, "  ЕдА  ", new BigDecimal("0.0300"),
                new BigDecimal("0.02400"), new BigDecimal("0.00600"));

        BudgetNotification notification = BudgetNotification.fromSummary(summary).orElseThrow();

        assertEquals(summary.categoryId(), notification.categoryId());
        assertEquals(summary.categoryName(), notification.categoryName());
        assertEquals(summary.limit(), notification.limit());
        assertEquals(summary.spent(), notification.spent());
        assertEquals(summary.remaining(), notification.remaining());
        assertEquals(APPROACHING_LIMIT, notification.status());
    }

    @Test
    void shouldDeriveRemainingFromStoredAmountsEvenWhenSummaryUsesDifferentScale() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, FOOD, new BigDecimal("4000.00"),
                new BigDecimal("3200"), new BigDecimal("800"));

        BudgetNotification notification = BudgetNotification.fromSummary(summary).orElseThrow();

        assertEquals(new BigDecimal("800.00"), notification.remaining());
    }
}

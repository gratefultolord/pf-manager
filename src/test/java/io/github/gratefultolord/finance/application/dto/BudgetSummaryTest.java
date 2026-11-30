package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BudgetSummaryTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String CATEGORY_NAME = "Еда";
    private static final BigDecimal LIMIT = new BigDecimal("4000");
    private static final BigDecimal SPENT = new BigDecimal("800");
    private static final BigDecimal REMAINING = new BigDecimal("3200");

    @Test
    void shouldCreateConsistentSummary() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, SPENT, REMAINING);

        assertEquals(CATEGORY_ID, summary.categoryId());
        assertEquals(CATEGORY_NAME, summary.categoryName());
        assertEquals(LIMIT, summary.limit());
        assertEquals(SPENT, summary.spent());
        assertEquals(REMAINING, summary.remaining());
    }

    @Test
    void shouldRejectNullComponents() {
        assertThrows(NullPointerException.class, () -> new BudgetSummary(null, CATEGORY_NAME, LIMIT, SPENT, REMAINING));
        assertThrows(NullPointerException.class, () -> new BudgetSummary(CATEGORY_ID, null, LIMIT, SPENT, REMAINING));
        assertThrows(NullPointerException.class, () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, null, SPENT, REMAINING));
        assertThrows(NullPointerException.class, () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, null, REMAINING));
        assertThrows(NullPointerException.class, () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, SPENT, null));
    }

    @Test
    void shouldRejectEmptyAndWhitespaceOnlyCategoryNames() {
        assertThrows(IllegalArgumentException.class, () -> new BudgetSummary(CATEGORY_ID, "", LIMIT, SPENT, REMAINING));
        assertThrows(IllegalArgumentException.class, () -> new BudgetSummary(CATEGORY_ID, " \t ", LIMIT, SPENT, REMAINING));
    }

    @Test
    void shouldRejectZeroLimitEvenWhenRemainingIsConsistent() {
        assertThrows(IllegalArgumentException.class,
                () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, BigDecimal.ZERO, SPENT, SPENT.negate()));
    }

    @Test
    void shouldRejectNegativeLimitEvenWhenRemainingIsConsistent() {
        BigDecimal negativeLimit = BigDecimal.ONE.negate();

        assertThrows(IllegalArgumentException.class,
                () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, negativeLimit, BigDecimal.ZERO, negativeLimit));
    }

    @Test
    void shouldRejectNegativeSpentEvenWhenRemainingIsConsistent() {
        BigDecimal negativeSpent = BigDecimal.ONE.negate();

        assertThrows(IllegalArgumentException.class,
                () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, negativeSpent, new BigDecimal("4001")));
    }

    @Test
    void shouldAcceptZeroSpent() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, BigDecimal.ZERO, LIMIT);

        assertEquals(BigDecimal.ZERO, summary.spent());
        assertEquals(LIMIT, summary.remaining());
    }

    @Test
    void shouldAcceptZeroRemaining() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, LIMIT, BigDecimal.ZERO);

        assertEquals(BigDecimal.ZERO, summary.remaining());
    }

    @Test
    void shouldAcceptNegativeRemaining() {
        BigDecimal remaining = new BigDecimal("-500");

        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, new BigDecimal("4500"), remaining);

        assertEquals(remaining, summary.remaining());
    }

    @Test
    void shouldRejectInconsistentRemaining() {
        assertThrows(IllegalArgumentException.class,
                () -> new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, LIMIT, SPENT, LIMIT));
    }

    @Test
    void shouldAcceptNumericallyConsistentAmountsWithDifferentScales() {
        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, CATEGORY_NAME, new BigDecimal("4000.00"),
                new BigDecimal("800.0"), new BigDecimal("3200"));

        assertEquals(0, REMAINING.compareTo(summary.remaining()));
    }

    @Test
    void shouldPreserveOriginalCategoryNameAndMonetaryScales() {
        String name = "  ЕдА  ";
        BigDecimal limit = new BigDecimal("4000.000");
        BigDecimal spent = new BigDecimal("800.00");
        BigDecimal remaining = new BigDecimal("3200.0");

        BudgetSummary summary = new BudgetSummary(CATEGORY_ID, name, limit, spent, remaining);

        assertEquals(name, summary.categoryName());
        assertEquals(limit, summary.limit());
        assertEquals(spent, summary.spent());
        assertEquals(remaining, summary.remaining());
    }
}

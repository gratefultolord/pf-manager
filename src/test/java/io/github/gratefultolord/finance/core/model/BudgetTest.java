package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BudgetTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final BigDecimal INITIAL_LIMIT = new BigDecimal("500.00");

    @Test
    void shouldCreateBudgetWithValidFields() {
        Budget budget = new Budget(CATEGORY_ID, INITIAL_LIMIT);

        assertEquals(CATEGORY_ID, budget.getCategoryId());
        assertEquals(INITIAL_LIMIT, budget.getLimit());
    }

    @Test
    void shouldRejectNullCategoryId() {
        assertThrows(NullPointerException.class, () -> new Budget(null, INITIAL_LIMIT));
    }

    @Test
    void shouldRejectNullLimit() {
        assertThrows(NullPointerException.class, () -> new Budget(CATEGORY_ID, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.01", "-100.00"})
    void shouldRejectNonPositiveLimit(String value) {
        BigDecimal limit = new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> new Budget(CATEGORY_ID, limit));
    }

    @Test
    void shouldIncreaseLimit() {
        Budget budget = new Budget(CATEGORY_ID, INITIAL_LIMIT);
        BigDecimal increasedLimit = new BigDecimal("750.00");

        budget.updateLimit(increasedLimit);

        assertEquals(increasedLimit, budget.getLimit());
    }

    @Test
    void shouldDecreaseLimit() {
        Budget budget = new Budget(CATEGORY_ID, INITIAL_LIMIT);
        BigDecimal decreasedLimit = new BigDecimal("0.01");

        budget.updateLimit(decreasedLimit);

        assertEquals(decreasedLimit, budget.getLimit());
    }

    @Test
    void shouldRejectNullLimitWhenUpdatingAndPreserveLimit() {
        Budget budget = new Budget(CATEGORY_ID, INITIAL_LIMIT);

        assertThrows(NullPointerException.class, () -> budget.updateLimit(null));

        assertEquals(INITIAL_LIMIT, budget.getLimit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.01", "-100.00"})
    void shouldRejectNonPositiveLimitWhenUpdatingAndPreserveLimit(String value) {
        Budget budget = new Budget(CATEGORY_ID, INITIAL_LIMIT);
        BigDecimal limit = new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> budget.updateLimit(limit));

        assertEquals(INITIAL_LIMIT, budget.getLimit());
    }
}

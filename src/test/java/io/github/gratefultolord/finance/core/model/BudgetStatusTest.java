package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BudgetStatusTest {
    @Test
    void shouldRejectNullLimit() {
        assertThrows(NullPointerException.class, () -> BudgetStatus.evaluate(null, BigDecimal.ZERO));
    }

    @Test
    void shouldRejectNullSpent() {
        assertThrows(NullPointerException.class, () -> BudgetStatus.evaluate(BigDecimal.TEN, null));
    }

    @Test
    void shouldRejectZeroLimit() {
        assertThrows(IllegalArgumentException.class, () -> BudgetStatus.evaluate(BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Test
    void shouldRejectNegativeLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> BudgetStatus.evaluate(new BigDecimal("-0.01"), BigDecimal.ZERO));
    }

    @Test
    void shouldRejectNegativeSpent() {
        assertThrows(IllegalArgumentException.class,
                () -> BudgetStatus.evaluate(BigDecimal.TEN, new BigDecimal("-0.01")));
    }

    @ParameterizedTest
    @CsvSource({
            "4000, 0, NORMAL",
            "4000, 2000, NORMAL",
            "4000, 3160, NORMAL",
            "4000, 3199.999999, NORMAL",
            "4000, 3200, APPROACHING_LIMIT",
            "4000, 3200.000001, APPROACHING_LIMIT",
            "4000, 3600, APPROACHING_LIMIT",
            "4000, 3999.999999, APPROACHING_LIMIT",
            "4000, 4000, LIMIT_REACHED",
            "4000, 4000.000001, LIMIT_EXCEEDED",
            "4000, 8000, LIMIT_EXCEEDED",
            "4000.00, 4000.0, LIMIT_REACHED",
            "0.03, 0.01, NORMAL",
            "0.03, 0.023999, NORMAL",
            "0.03, 0.024, APPROACHING_LIMIT",
            "0.03, 0.03, LIMIT_REACHED",
            "0.03, 0.030001, LIMIT_EXCEEDED",
            "1.25, 0.99999999999999999999999999999999, NORMAL",
            "1.25, 1.00000000000000000000000000000000, APPROACHING_LIMIT",
            "1.25, 1.00000000000000000000000000000001, APPROACHING_LIMIT",
            "4E+3, 3.2E+3, APPROACHING_LIMIT",
            "4E+3, 4.000E+3, LIMIT_REACHED",
            "4E+3, 4.000001E+3, LIMIT_EXCEEDED"
    })
    void shouldEvaluateBudgetStatus(String limit, String spent, BudgetStatus expected) {
        assertEquals(expected, BudgetStatus.evaluate(new BigDecimal(limit), new BigDecimal(spent)));
    }
}

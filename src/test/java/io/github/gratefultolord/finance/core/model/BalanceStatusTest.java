package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BalanceStatusTest {
    @Test
    void shouldRejectNullBalance() {
        assertThrows(NullPointerException.class, () -> BalanceStatus.evaluate(null));
    }

    @ParameterizedTest
    @CsvSource({
            "1000, POSITIVE",
            "0.01, POSITIVE",
            "0.000000000001, POSITIVE",
            "0, ZERO",
            "0.00, ZERO",
            "-0.000, ZERO",
            "0E+3, ZERO",
            "-1000, NEGATIVE",
            "-0.01, NEGATIVE",
            "-0.000000000001, NEGATIVE",
            "1E+10, POSITIVE",
            "-1E+10, NEGATIVE"
    })
    void shouldEvaluateBalanceStatus(String balance, BalanceStatus expected) {
        assertEquals(expected, BalanceStatus.evaluate(new BigDecimal(balance)));
    }
}

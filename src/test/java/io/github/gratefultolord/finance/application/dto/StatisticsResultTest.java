package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticsResultTest {
    private static final String DATA = "result";
    private static final String TRAVEL = "Путешествия";
    private static final String COMMUNICATIONS = "Связь";

    @Test
    void shouldCreateResultWithoutWarnings() {
        StatisticsResult<String> result = new StatisticsResult<>(DATA, Set.of());

        assertEquals(DATA, result.data());
        assertTrue(result.missingCategoryNames().isEmpty());
        assertFalse(result.hasMissingCategories());
    }

    @Test
    void shouldCreateResultWithWarnings() {
        StatisticsResult<String> result = new StatisticsResult<>(DATA, Set.of(TRAVEL, COMMUNICATIONS));

        assertEquals(DATA, result.data());
        assertEquals(Set.of(TRAVEL, COMMUNICATIONS), result.missingCategoryNames());
        assertTrue(result.hasMissingCategories());
    }

    @Test
    void shouldSupportFinanceSummaryData() {
        FinanceSummary summary = new FinanceSummary(BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("9"));

        StatisticsResult<FinanceSummary> result = new StatisticsResult<>(summary, Set.of());

        assertSame(summary, result.data());
    }

    @Test
    void shouldSupportListData() {
        List<String> values = List.of("Еда", "Транспорт");

        StatisticsResult<List<String>> result = new StatisticsResult<>(values, Set.of(TRAVEL));

        assertSame(values, result.data());
    }

    @Test
    void shouldRejectNullData() {
        assertThrows(NullPointerException.class, () -> new StatisticsResult<>(null, Set.of()));
    }

    @Test
    void shouldRejectNullMissingCategoryNames() {
        assertThrows(NullPointerException.class, () -> new StatisticsResult<>(DATA, null));
    }

    @Test
    void shouldRejectNullMissingCategoryName() {
        Set<String> names = new HashSet<>();
        names.add(TRAVEL);
        names.add(null);

        assertThrows(NullPointerException.class, () -> new StatisticsResult<>(DATA, names));
    }

    @Test
    void shouldRejectEmptyMissingCategoryName() {
        assertThrows(IllegalArgumentException.class, () -> new StatisticsResult<>(DATA, Set.of("")));
    }

    @Test
    void shouldRejectWhitespaceOnlyMissingCategoryName() {
        assertThrows(IllegalArgumentException.class, () -> new StatisticsResult<>(DATA, Set.of(TRAVEL, " \t\u2003")));
    }

    @Test
    void shouldKeepMissingCategoryNamesAsProvided() {
        Set<String> names = Set.of("  ПуТешествия  ", "путешествия");

        StatisticsResult<String> result = new StatisticsResult<>(DATA, names);

        assertEquals(names, result.missingCategoryNames());
    }

    @Test
    void shouldReturnUnmodifiableMissingCategoryNames() {
        StatisticsResult<String> result = new StatisticsResult<>(DATA, Set.of(TRAVEL));

        assertThrows(UnsupportedOperationException.class, () -> result.missingCategoryNames().add(COMMUNICATIONS));
        assertThrows(UnsupportedOperationException.class, () -> result.missingCategoryNames().remove(TRAVEL));
        assertEquals(Set.of(TRAVEL), result.missingCategoryNames());
    }

    @Test
    void shouldKeepMissingCategorySnapshotIndependentOfOriginalSet() {
        Set<String> names = new HashSet<>(Set.of(TRAVEL));
        StatisticsResult<String> result = new StatisticsResult<>(DATA, names);

        names.remove(TRAVEL);
        names.add(COMMUNICATIONS);

        assertEquals(Set.of(TRAVEL), result.missingCategoryNames());
    }
}

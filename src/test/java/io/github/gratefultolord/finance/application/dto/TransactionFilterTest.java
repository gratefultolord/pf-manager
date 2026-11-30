package io.github.gratefultolord.finance.application.dto;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.TransactionType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionFilterTest {
    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 11, 30);
    private static final String FOOD = "Еда";
    private static final String TRANSPORT = "Транспорт";

    @Test
    void shouldCreateFilterWithAllCriteria() {
        Set<String> categories = Set.of(FOOD, TRANSPORT);

        TransactionFilter filter = new TransactionFilter(FROM, TO, TransactionType.EXPENSE, categories);

        assertEquals(FROM, filter.from());
        assertEquals(TO, filter.to());
        assertEquals(TransactionType.EXPENSE, filter.type());
        assertEquals(categories, filter.categoryNames());
    }

    @Test
    void shouldCreateUnrestrictedFilter() {
        TransactionFilter filter = TransactionFilter.all();

        assertNull(filter.from());
        assertNull(filter.to());
        assertNull(filter.type());
        assertTrue(filter.categoryNames().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> filter.categoryNames().add(FOOD));
    }

    @Test
    void shouldAllowBothDateBoundsToBeOmitted() {
        TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of(FOOD));

        assertNull(filter.from());
        assertNull(filter.to());
    }

    @Test
    void shouldAllowOnlyStartDate() {
        TransactionFilter filter = new TransactionFilter(FROM, null, null, Set.of());

        assertEquals(FROM, filter.from());
        assertNull(filter.to());
    }

    @Test
    void shouldAllowOnlyEndDate() {
        TransactionFilter filter = new TransactionFilter(null, TO, null, Set.of());

        assertNull(filter.from());
        assertEquals(TO, filter.to());
    }

    @Test
    void shouldAllowEqualDateBounds() {
        TransactionFilter filter = new TransactionFilter(FROM, FROM, null, Set.of());

        assertEquals(FROM, filter.from());
        assertEquals(FROM, filter.to());
    }

    @Test
    void shouldRejectReversedDateRange() {
        assertThrows(IllegalArgumentException.class, () -> new TransactionFilter(TO, FROM, null, Set.of()));
    }

    @Test
    void shouldAllowNullTransactionType() {
        TransactionFilter filter = new TransactionFilter(FROM, TO, null, Set.of(FOOD));

        assertNull(filter.type());
    }

    @Test
    void shouldAllowIncomeType() {
        TransactionFilter filter = new TransactionFilter(null, null, TransactionType.INCOME, Set.of());

        assertEquals(TransactionType.INCOME, filter.type());
    }

    @Test
    void shouldAllowExpenseType() {
        TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of());

        assertEquals(TransactionType.EXPENSE, filter.type());
    }

    @Test
    void shouldAllowEmptyCategoryNames() {
        TransactionFilter filter = new TransactionFilter(FROM, TO, TransactionType.INCOME, Set.of());

        assertTrue(filter.categoryNames().isEmpty());
    }

    @Test
    void shouldRejectNullCategoryNamesSet() {
        assertThrows(NullPointerException.class, () -> new TransactionFilter(null, null, null, null));
    }

    @Test
    void shouldRejectNullCategoryNameInSet() {
        Set<String> names = new HashSet<>();
        names.add(FOOD);
        names.add(null);

        assertThrows(NullPointerException.class, () -> new TransactionFilter(null, null, null, names));
    }

    @Test
    void shouldRejectEmptyCategoryName() {
        assertThrows(IllegalArgumentException.class, () -> new TransactionFilter(null, null, null, Set.of("")));
    }

    @Test
    void shouldRejectWhitespaceOnlyCategoryName() {
        assertThrows(IllegalArgumentException.class,
                () -> new TransactionFilter(null, null, null, Set.of(FOOD, " \t\n\u2003")));
    }

    @Test
    void shouldStripSurroundingWhitespaceFromCategoryNames() {
        TransactionFilter filter = new TransactionFilter(null, null, null,
                Set.of(" \tЕда\u2003", "  Коммунальные услуги  "));

        assertEquals(Set.of(FOOD, "Коммунальные услуги"), filter.categoryNames());
    }

    @Test
    void shouldPreserveCategoryNameCase() {
        TransactionFilter filter = new TransactionFilter(null, null, null, Set.of("  ЕдА  ", "еда"));

        assertEquals(Set.of("ЕдА", "еда"), filter.categoryNames());
    }

    @Test
    void shouldMergeNamesThatMatchAfterStrippingWhitespace() {
        TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, "  Еда  ", "\tЕда"));

        assertEquals(Set.of(FOOD), filter.categoryNames());
    }

    @Test
    void shouldReturnUnmodifiableCategoryNames() {
        TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));

        assertThrows(UnsupportedOperationException.class, () -> filter.categoryNames().add(TRANSPORT));
        assertThrows(UnsupportedOperationException.class, () -> filter.categoryNames().remove(FOOD));

        assertEquals(Set.of(FOOD), filter.categoryNames());
    }

    @Test
    void shouldKeepCategorySnapshotIndependentOfOriginalSet() {
        Set<String> names = new HashSet<>(Set.of(FOOD));
        TransactionFilter filter = new TransactionFilter(null, null, null, names);

        names.remove(FOOD);
        names.add(TRANSPORT);

        assertEquals(Set.of(FOOD), filter.categoryNames());
    }
}

package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.TransactionType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CategoryStatisticsTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final String FOOD = "Еда";
    private static final TransactionType EXPENSE = TransactionType.EXPENSE;

    @Test
    void shouldCreateIncomeStatistics() {
        BigDecimal total = new BigDecimal("60000");

        CategoryStatistics statistics = new CategoryStatistics(ID, "Зарплата", TransactionType.INCOME, total);

        assertEquals(ID, statistics.categoryId());
        assertEquals("Зарплата", statistics.categoryName());
        assertEquals(TransactionType.INCOME, statistics.type());
        assertEquals(total, statistics.totalAmount());
    }

    @Test
    void shouldCreateExpenseStatisticsWithPositiveTotal() {
        CategoryStatistics statistics = new CategoryStatistics(ID, FOOD, EXPENSE, BigDecimal.TEN);

        assertEquals(ID, statistics.categoryId());
        assertEquals(FOOD, statistics.categoryName());
        assertEquals(EXPENSE, statistics.type());
        assertEquals(BigDecimal.TEN, statistics.totalAmount());
    }

    @Test
    void shouldRejectNullCategoryId() {
        assertThrows(NullPointerException.class, () -> new CategoryStatistics(null, FOOD, EXPENSE, BigDecimal.ONE));
    }

    @Test
    void shouldRejectNullCategoryName() {
        assertThrows(NullPointerException.class, () -> new CategoryStatistics(ID, null, EXPENSE, BigDecimal.ONE));
    }

    @Test
    void shouldRejectNullTransactionType() {
        assertThrows(NullPointerException.class, () -> new CategoryStatistics(ID, FOOD, null, BigDecimal.ONE));
    }

    @Test
    void shouldRejectNullTotalAmount() {
        assertThrows(NullPointerException.class, () -> new CategoryStatistics(ID, FOOD, EXPENSE, null));
    }

    @Test
    void shouldRejectEmptyCategoryName() {
        assertThrows(IllegalArgumentException.class, () -> new CategoryStatistics(ID, "", EXPENSE, BigDecimal.ONE));
    }

    @Test
    void shouldRejectWhitespaceOnlyCategoryName() {
        assertThrows(IllegalArgumentException.class, () -> new CategoryStatistics(ID, " \t\u2003", EXPENSE, BigDecimal.ONE));
    }

    @Test
    void shouldRejectNegativeTotalAmount() {
        assertThrows(IllegalArgumentException.class,
                () -> new CategoryStatistics(ID, FOOD, EXPENSE, new BigDecimal("-0.01")));
    }

    @Test
    void shouldAcceptZeroTotalAmount() {
        CategoryStatistics statistics = new CategoryStatistics(ID, FOOD, EXPENSE, BigDecimal.ZERO);

        assertEquals(BigDecimal.ZERO, statistics.totalAmount());
    }

    @Test
    void shouldPreserveFractionalTotalAndScale() {
        BigDecimal total = new BigDecimal("0.300100");

        CategoryStatistics statistics = new CategoryStatistics(ID, FOOD, EXPENSE, total);

        assertEquals(total, statistics.totalAmount());
    }

    @Test
    void shouldPreserveOriginalCategoryName() {
        String name = "  ЕдА  ";

        CategoryStatistics statistics = new CategoryStatistics(ID, name, EXPENSE, BigDecimal.ONE);

        assertEquals(name, statistics.categoryName());
    }
}

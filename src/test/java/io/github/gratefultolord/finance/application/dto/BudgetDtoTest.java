package io.github.gratefultolord.finance.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.Budget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BudgetDtoTest {
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final BigDecimal LIMIT = new BigDecimal("4000");

    @Test
    void shouldCreateDto() {
        BudgetDto dto = new BudgetDto(CATEGORY_ID, LIMIT);

        assertEquals(CATEGORY_ID, dto.categoryId());
        assertEquals(LIMIT, dto.limit());
    }

    @Test
    void shouldRejectNullCategoryId() {
        assertThrows(NullPointerException.class, () -> new BudgetDto(null, LIMIT));
    }

    @Test
    void shouldRejectNullLimit() {
        assertThrows(NullPointerException.class, () -> new BudgetDto(CATEGORY_ID, null));
    }

    @Test
    void shouldRejectZeroLimit() {
        assertThrows(IllegalArgumentException.class, () -> new BudgetDto(CATEGORY_ID, new BigDecimal("0.00")));
    }

    @Test
    void shouldRejectNegativeLimit() {
        assertThrows(IllegalArgumentException.class, () -> new BudgetDto(CATEGORY_ID, new BigDecimal("-0.01")));
    }

    @Test
    void shouldPreserveFractionalLimitAndScale() {
        BigDecimal limit = new BigDecimal("123.45600");

        BudgetDto dto = new BudgetDto(CATEGORY_ID, limit);

        assertEquals(limit, dto.limit());
    }

    @Test
    void shouldConvertBudgetToDto() {
        Budget budget = new Budget(CATEGORY_ID, LIMIT);

        assertEquals(new BudgetDto(CATEGORY_ID, LIMIT), BudgetDto.fromBudget(budget));
    }

    @Test
    void shouldRejectNullBudget() {
        assertThrows(NullPointerException.class, () -> BudgetDto.fromBudget(null));
    }

    @Test
    void shouldKeepDtoUnchangedAfterOriginalBudgetChanges() {
        Budget budget = new Budget(CATEGORY_ID, LIMIT);
        BudgetDto before = BudgetDto.fromBudget(budget);

        budget.updateLimit(BigDecimal.TEN);

        assertEquals(new BudgetDto(CATEGORY_ID, LIMIT), before);
        assertEquals(new BudgetDto(CATEGORY_ID, BigDecimal.TEN), BudgetDto.fromBudget(budget));
    }
}

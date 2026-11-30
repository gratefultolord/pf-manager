package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletReplacementTest {
    @Test
    void shouldReplaceAllContentsAndKeepIdOrderAndIndependentCategoriesAndBudgets() {
        Wallet target = Wallet.create();
        var targetId = target.getId();
        var old = target.createCategory("Old", EXPENSE).getId();
        target.setBudget(old, new BigDecimal("7"));
        target.createTransaction(BigDecimal.ONE, EXPENSE, old);
        Wallet source = Wallet.create();
        var food = source.createCategory("Food", EXPENSE).getId();
        var pay = source.createCategory("Pay", INCOME).getId();
        var expense = source.createTransaction(new BigDecimal("50.25"), EXPENSE, food);
        var income = source.createTransaction(new BigDecimal("20.00"), INCOME, pay);
        source.setBudget(food, new BigDecimal("4E+1"));

        target.replaceContentsFrom(source);

        assertEquals(targetId, target.getId());
        assertTrue(target.findCategoryById(old).isEmpty());
        assertEquals(List.of(expense, income), target.getTransactions());
        assertEquals(new BigDecimal("-30.25"), target.getBalance());
        assertEquals(new BigDecimal("-10.25"), target.getRemainingBudget(food));

        source.renameCategory(food, "Groceries");
        source.setBudget(food, new BigDecimal("25"));
        target.createTransaction(BigDecimal.ONE, EXPENSE, food);
        assertEquals("Food", target.findCategoryById(food).orElseThrow().getName());
        assertEquals(new BigDecimal("4E+1"), target.findBudgetByCategoryId(food).orElseThrow().getLimit());
        assertEquals(List.of(expense, income), source.getTransactions());
        assertThrows(IllegalArgumentException.class, () -> target.setBudget(pay, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> target.addTransaction(expense));
    }

    @Test
    void shouldSupportEmptyAndSelfReplacementAndRejectNullWithoutMutating() {
        Wallet target = Wallet.create();
        var id = target.getId();
        var category = target.createCategory("Food", EXPENSE).getId();
        target.setBudget(category, BigDecimal.TEN);
        var transaction = target.createTransaction(BigDecimal.ONE, EXPENSE, category);

        target.replaceContentsFrom(target);
        assertThrows(NullPointerException.class, () -> target.replaceContentsFrom(null));
        assertEquals(List.of(transaction), target.getTransactions());
        assertEquals(new BigDecimal("9"), target.getRemainingBudget(category));

        target.replaceContentsFrom(Wallet.create());
        assertEquals(id, target.getId());
        assertTrue(target.getTransactions().isEmpty());
        assertTrue(target.getCategories().isEmpty());
        assertTrue(target.getBudgets().isEmpty());
    }
}

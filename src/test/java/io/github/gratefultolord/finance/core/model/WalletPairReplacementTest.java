package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletPairReplacementTest {
    @Test
    void shouldValidateTheSecondReplacementBeforeChangingTheFirstWallet() {
        Wallet first = Wallet.create();
        Wallet second = Wallet.create();
        Wallet updatedFirst = new Wallet(first.getId());
        updatedFirst.createCategory("Prepared", EXPENSE);
        var originalFirst = first.createCategory("First", EXPENSE);
        var originalSecond = second.createCategory("Second", EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> Wallet.replaceBothContents(first, updatedFirst, second, Wallet.create()));
        assertThrows(NullPointerException.class, () -> Wallet.replaceBothContents(first, updatedFirst, second, null));
        assertThrows(IllegalArgumentException.class, () -> Wallet.replaceBothContents(first, updatedFirst, first, updatedFirst));

        assertEquals("First", first.findCategoryById(originalFirst.getId()).orElseThrow().getName());
        assertEquals("Second", second.findCategoryById(originalSecond.getId()).orElseThrow().getName());
        assertTrue(first.findCategoryByName("Prepared").isEmpty());
    }

    @Test
    void shouldInstallTwoDetachedCopiesWithMatchingWalletIds() {
        Wallet first = Wallet.create();
        Wallet second = Wallet.create();
        Wallet firstSource = new Wallet(first.getId());
        Wallet secondSource = new Wallet(second.getId());
        var firstCategory = firstSource.createCategory("First", EXPENSE);
        var secondCategory = secondSource.createCategory("Second", EXPENSE);
        firstSource.setBudget(firstCategory.getId(), BigDecimal.ONE);
        secondSource.setBudget(secondCategory.getId(), BigDecimal.TEN);
        secondSource.createTransaction(BigDecimal.ONE, EXPENSE, secondCategory.getId());

        Wallet.replaceBothContents(first, firstSource, second, secondSource);
        first.renameCategory(firstCategory.getId(), "Changed");
        secondSource.setBudget(secondCategory.getId(), BigDecimal.ONE);

        assertEquals(firstSource.getId(), first.getId());
        assertEquals(secondSource.getId(), second.getId());
        assertEquals("First", firstSource.findCategoryById(firstCategory.getId()).orElseThrow().getName());
        assertEquals(new BigDecimal("9"), second.getRemainingBudget(secondCategory.getId()));
        assertEquals(secondSource.getTransactions(), second.getTransactions());
    }
}

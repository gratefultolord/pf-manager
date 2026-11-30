package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final BigDecimal AMOUNT = new BigDecimal("500.00");
    private static final TransactionType TYPE = TransactionType.EXPENSE;
    private static final UUID CATEGORY_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 30, 12, 0);

    @Test
    void shouldCreateTransactionWithValidFields() {
        Transaction transaction = new Transaction(ID, AMOUNT, TYPE, CATEGORY_ID, CREATED_AT);

        assertEquals(ID, transaction.getId());
        assertEquals(AMOUNT, transaction.getAmount());
        assertEquals(TYPE, transaction.getType());
        assertEquals(CATEGORY_ID, transaction.getCategoryId());
        assertEquals(CREATED_AT, transaction.getCreatedAt());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class,
                () -> new Transaction(null, AMOUNT, TYPE, CATEGORY_ID, CREATED_AT));
    }

    @Test
    void shouldRejectNullAmount() {
        assertThrows(NullPointerException.class,
                () -> new Transaction(ID, null, TYPE, CATEGORY_ID, CREATED_AT));
    }

    @Test
    void shouldRejectZeroAmount() {
        BigDecimal amount = new BigDecimal("0.00");

        assertThrows(IllegalArgumentException.class,
                () -> new Transaction(ID, amount, TYPE, CATEGORY_ID, CREATED_AT));
    }

    @Test
    void shouldRejectNegativeAmount() {
        BigDecimal amount = new BigDecimal("-0.01");

        assertThrows(IllegalArgumentException.class,
                () -> new Transaction(ID, amount, TYPE, CATEGORY_ID, CREATED_AT));
    }

    @Test
    void shouldRejectNullType() {
        assertThrows(NullPointerException.class,
                () -> new Transaction(ID, AMOUNT, null, CATEGORY_ID, CREATED_AT));
    }

    @Test
    void shouldRejectNullCategoryId() {
        assertThrows(NullPointerException.class,
                () -> new Transaction(ID, AMOUNT, TYPE, null, CREATED_AT));
    }

    @Test
    void shouldRejectNullCreatedAt() {
        assertThrows(NullPointerException.class,
                () -> new Transaction(ID, AMOUNT, TYPE, CATEGORY_ID, null));
    }

    @Test
    void shouldCreateTransactionUsingFactoryMethod() {
        LocalDateTime beforeCreation = LocalDateTime.now();

        Transaction transaction = Transaction.create(AMOUNT, TYPE, CATEGORY_ID);
        Transaction anotherTransaction = Transaction.create(AMOUNT, TYPE, CATEGORY_ID);
        LocalDateTime afterCreation = LocalDateTime.now();

        assertNotNull(transaction.getId());
        assertNotEquals(transaction.getId(), anotherTransaction.getId());
        assertEquals(AMOUNT, transaction.getAmount());
        assertEquals(TYPE, transaction.getType());
        assertEquals(CATEGORY_ID, transaction.getCategoryId());
        assertTrue(!transaction.getCreatedAt().isBefore(beforeCreation));
        assertTrue(!transaction.getCreatedAt().isAfter(afterCreation));
    }
}

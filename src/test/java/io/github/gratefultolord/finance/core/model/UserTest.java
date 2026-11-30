package io.github.gratefultolord.finance.core.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserTest {
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID WALLET_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final String USERNAME = "user_123";
    private static final String PASSWORD_HASH = "example-hash";

    @Test
    void shouldCreateUserWithValidFields() {
        Wallet wallet = new Wallet(WALLET_ID);

        User user = new User(USER_ID, USERNAME, PASSWORD_HASH, wallet);

        assertEquals(USER_ID, user.getId());
        assertEquals(USERNAME, user.getUsername());
        assertEquals(PASSWORD_HASH, user.getPasswordHash());
        assertSame(wallet, user.getWallet());
        assertEquals(WALLET_ID, user.getWallet().getId());
    }

    @Test
    void shouldCreateUserUsingFactoryMethod() {
        User user = User.create(USERNAME, PASSWORD_HASH);

        assertNotNull(user.getId());
        assertEquals(USERNAME, user.getUsername());
        assertEquals(PASSWORD_HASH, user.getPasswordHash());
        Wallet wallet = user.getWallet();
        assertNotNull(wallet.getId());
        assertTrue(wallet.getTransactions().isEmpty());
        assertTrue(wallet.getCategories().isEmpty());
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldGenerateUniqueIdsForNewUsers() {
        User first = User.create(USERNAME, PASSWORD_HASH);
        User second = User.create("another_user", PASSWORD_HASH);

        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void shouldCreateIndependentWalletsForNewUsers() {
        Wallet first = User.create(USERNAME, PASSWORD_HASH).getWallet();
        Wallet second = User.create("another_user", PASSWORD_HASH).getWallet();

        Category category = first.createCategory("Еда", TransactionType.EXPENSE);
        first.setBudget(category.getId(), BigDecimal.TEN);
        first.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        assertNotSame(first, second);
        assertNotEquals(first.getId(), second.getId());
        assertTrue(second.getCategories().isEmpty());
        assertTrue(second.getBudgets().isEmpty());
        assertTrue(second.getTransactions().isEmpty());
    }

    @Test
    void shouldRejectNullUsername() {
        Wallet wallet = new Wallet(WALLET_ID);

        assertThrows(NullPointerException.class, () -> new User(USER_ID, null, PASSWORD_HASH, wallet));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", "abcdefghijklmnopqrstu", "пользователь", "user name", " user", "user ",
            "user\tname", "user@123", "user-name"})
    void shouldRejectInvalidUsername(String username) {
        Wallet wallet = new Wallet(WALLET_ID);

        assertThrows(IllegalArgumentException.class, () -> new User(USER_ID, username, PASSWORD_HASH, wallet));
    }

    @ParameterizedTest
    @CsvSource({"a_1, a_1", "abcdefghijklmnopqrst, abcdefghijklmnopqrst", "UsEr_123, user_123"})
    void shouldAcceptAndNormalizeValidUsername(String username, String expected) {
        User user = new User(USER_ID, username, PASSWORD_HASH, new Wallet(WALLET_ID));

        assertEquals(expected, user.getUsername());
    }

    @Test
    void shouldRejectNullId() {
        Wallet wallet = new Wallet(WALLET_ID);

        assertThrows(NullPointerException.class, () -> new User(null, USERNAME, PASSWORD_HASH, wallet));
    }

    @Test
    void shouldRejectNullPasswordHash() {
        Wallet wallet = new Wallet(WALLET_ID);

        assertThrows(NullPointerException.class, () -> new User(USER_ID, USERNAME, null, wallet));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \t\n"})
    void shouldRejectBlankPasswordHash(String passwordHash) {
        Wallet wallet = new Wallet(WALLET_ID);

        assertThrows(IllegalArgumentException.class, () -> new User(USER_ID, USERNAME, passwordHash, wallet));
    }

    @Test
    void shouldRejectNullWallet() {
        assertThrows(NullPointerException.class, () -> new User(USER_ID, USERNAME, PASSWORD_HASH, null));
    }

    @Test
    void shouldPreservePasswordHashWithoutChanges() {
        String passwordHash = "  MixedCase-ExampleHash  ";

        User user = new User(USER_ID, USERNAME, passwordHash, new Wallet(WALLET_ID));

        assertEquals(passwordHash, user.getPasswordHash());
    }

    @Test
    void shouldExposeFinancialStateOfExistingWallet() {
        Wallet wallet = new Wallet(WALLET_ID);
        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        UUID categoryId = category.getId();
        wallet.setBudget(categoryId, BigDecimal.TEN);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, categoryId);

        Wallet storedWallet = new User(USER_ID, USERNAME, PASSWORD_HASH, wallet).getWallet();

        assertEquals(WALLET_ID, storedWallet.getId());
        assertEquals(List.of(transaction), storedWallet.getTransactions());
        assertEquals(0, BigDecimal.ONE.negate().compareTo(storedWallet.getBalance()));
        assertEquals(0, new BigDecimal("9").compareTo(storedWallet.getRemainingBudget(categoryId)));
    }
}

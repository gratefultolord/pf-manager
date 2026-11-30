package io.github.gratefultolord.finance.core.model;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserAccountTest {
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID WALLET_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final String USERNAME = "alice_123";
    private static final String PASSWORD_HASH = "Example-Password-Hash";

    @Test
    void shouldCreateAccountWithValidComponents() {
        UserAccount account = new UserAccount(USER_ID, USERNAME, PASSWORD_HASH, WALLET_ID);

        assertEquals(USER_ID, account.id());
        assertEquals(USERNAME, account.username());
        assertEquals(PASSWORD_HASH, account.passwordHash());
        assertEquals(WALLET_ID, account.walletId());
    }

    @Test
    void shouldNormalizeUsername() {
        UserAccount account = new UserAccount(USER_ID, "AlIcE_123", PASSWORD_HASH, WALLET_ID);

        assertEquals(USERNAME, account.username());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", " alice ", "user@123", "пользователь", "abcdefghijklmnopqrstu"})
    void shouldRejectInvalidUsername(String username) {
        assertThrows(IllegalArgumentException.class,
                () -> new UserAccount(USER_ID, username, PASSWORD_HASH, WALLET_ID));
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () -> new UserAccount(null, USERNAME, PASSWORD_HASH, WALLET_ID));
    }

    @Test
    void shouldRejectNullUsername() {
        assertThrows(NullPointerException.class, () -> new UserAccount(USER_ID, null, PASSWORD_HASH, WALLET_ID));
    }

    @Test
    void shouldRejectNullPasswordHash() {
        assertThrows(NullPointerException.class, () -> new UserAccount(USER_ID, USERNAME, null, WALLET_ID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \t\n"})
    void shouldRejectBlankPasswordHash(String passwordHash) {
        assertThrows(IllegalArgumentException.class,
                () -> new UserAccount(USER_ID, USERNAME, passwordHash, WALLET_ID));
    }

    @Test
    void shouldRejectNullWalletId() {
        assertThrows(NullPointerException.class, () -> new UserAccount(USER_ID, USERNAME, PASSWORD_HASH, null));
    }

    @Test
    void shouldPreservePasswordHashWithoutChanges() {
        String passwordHash = "  MixedCase-ExampleHash  ";

        UserAccount account = new UserAccount(USER_ID, USERNAME, passwordHash, WALLET_ID);

        assertEquals(passwordHash, account.passwordHash());
    }

    @Test
    void shouldCreateAccountFromUser() {
        User user = new User(USER_ID, USERNAME, PASSWORD_HASH, new Wallet(WALLET_ID));

        UserAccount account = UserAccount.fromUser(user);

        assertEquals(USER_ID, account.id());
        assertEquals(USERNAME, account.username());
        assertEquals(PASSWORD_HASH, account.passwordHash());
        assertEquals(WALLET_ID, account.walletId());
    }

    @Test
    void shouldRejectNullUser() {
        assertThrows(NullPointerException.class, () -> UserAccount.fromUser(null));
    }

    @Test
    void shouldBeEqualWhenComponentsMatch() {
        UserAccount first = new UserAccount(USER_ID, USERNAME, PASSWORD_HASH, WALLET_ID);
        UserAccount second = new UserAccount(USER_ID, USERNAME, PASSWORD_HASH, WALLET_ID);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldOmitPasswordHashFromToString() {
        UserAccount account = new UserAccount(USER_ID, USERNAME, PASSWORD_HASH, WALLET_ID);

        assertFalse(account.toString().contains(PASSWORD_HASH));
    }
}

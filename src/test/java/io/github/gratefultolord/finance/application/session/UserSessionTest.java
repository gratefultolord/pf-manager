package io.github.gratefultolord.finance.application.session;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSessionTest {
    private static final String PASSWORD_HASH = "example-password-hash";

    private final UserSession session = new UserSession();

    @Test
    void shouldStartUnauthenticated() {
        assertFalse(session.isAuthenticated());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void shouldRequireAnActiveSession() {
        IllegalStateException exception = assertThrows(IllegalStateException.class, session::requireCurrentUser);

        assertEquals("No active user session", exception.getMessage());
    }

    @Test
    void shouldStartSessionAndReturnOriginalUser() {
        User alice = User.create("alice", PASSWORD_HASH);

        session.start(alice);

        assertTrue(session.isAuthenticated());
        assertSame(alice, session.getCurrentUser().orElseThrow());
        assertSame(alice, session.requireCurrentUser());
    }

    @Test
    void shouldRejectNullWhenSessionIsInactive() {
        assertThrows(NullPointerException.class, () -> session.start(null));

        assertFalse(session.isAuthenticated());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void shouldRejectNullWhenSessionIsActiveAndKeepCurrentUser() {
        User alice = User.create("alice", PASSWORD_HASH);
        session.start(alice);

        assertThrows(NullPointerException.class, () -> session.start(null));

        assertSame(alice, session.requireCurrentUser());
    }

    @Test
    void shouldRejectStartingSessionAgainForSameUser() {
        User alice = User.create("alice", PASSWORD_HASH);
        session.start(alice);

        assertThrows(IllegalStateException.class, () -> session.start(alice));

        assertSame(alice, session.requireCurrentUser());
    }

    @Test
    void shouldRejectSwitchingUsersWhileSessionIsActive() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        session.start(alice);

        assertThrows(IllegalStateException.class, () -> session.start(bob));

        assertSame(alice, session.requireCurrentUser());
    }

    @Test
    void shouldClearActiveSessionAndRejectRequiringItsUser() {
        session.start(User.create("alice", PASSWORD_HASH));

        session.clear();

        assertFalse(session.isAuthenticated());
        assertTrue(session.getCurrentUser().isEmpty());
        IllegalStateException exception = assertThrows(IllegalStateException.class, session::requireCurrentUser);
        assertEquals("No active user session", exception.getMessage());
    }

    @Test
    void shouldAllowRepeatedClearAfterLogout() {
        session.start(User.create("alice", PASSWORD_HASH));
        session.clear();

        session.clear();

        assertFalse(session.isAuthenticated());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void shouldAllowClearOnNewSession() {
        session.clear();

        assertFalse(session.isAuthenticated());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void shouldAllowAnotherUserAfterClear() {
        session.start(User.create("alice", PASSWORD_HASH));
        session.clear();
        User bob = User.create("bob", PASSWORD_HASH);

        session.start(bob);

        assertSame(bob, session.requireCurrentUser());
    }

    @Test
    void shouldPreserveWalletStateAfterClear() {
        User alice = User.create("alice", PASSWORD_HASH);
        session.start(alice);
        Wallet wallet = session.requireCurrentUser().getWallet();
        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        wallet.setBudget(category.getId(), BigDecimal.TEN);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        session.clear();

        assertSame(wallet, alice.getWallet());
        assertEquals(category.getId(), wallet.findCategoryByName("Еда").orElseThrow().getId());
        assertEquals(List.of(transaction), wallet.getTransactions());
        assertEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(category.getId()).orElseThrow().getLimit());
    }

    @Test
    void shouldKeepSessionsIndependent() {
        UserSession secondSession = new UserSession();
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        session.start(alice);
        assertFalse(secondSession.isAuthenticated());
        secondSession.start(bob);
        assertSame(alice, session.requireCurrentUser());
        assertSame(bob, secondSession.requireCurrentUser());

        session.clear();

        assertFalse(session.isAuthenticated());
        assertSame(bob, secondSession.requireCurrentUser());
    }
}

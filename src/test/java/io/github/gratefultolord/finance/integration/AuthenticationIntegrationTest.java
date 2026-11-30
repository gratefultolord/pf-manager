package io.github.gratefultolord.finance.integration;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.exception.AuthenticationException;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthenticationIntegrationTest {
    private static final String TEST_PASSWORD = "example-password";

    private final UserRepository repository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
    private final AuthService authService = new AuthService(repository, passwordHasher);
    private final UserSession session = new UserSession();
    private final char[] password = TEST_PASSWORD.toCharArray();

    @AfterEach
    void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Test
    void shouldCompleteAuthenticationLifecycle() {
        User registered = authService.register("Alice", password);
        assertSame(registered, repository.findByUsername("alice").orElseThrow());
        assertFalse(session.isAuthenticated());

        session.start(authService.login("ALICE", password));
        Wallet wallet = session.requireCurrentUser().getWallet();
        Category salary = wallet.createCategory("Зарплата", TransactionType.INCOME);
        Category food = wallet.createCategory("Еда", TransactionType.EXPENSE);
        Transaction income = wallet.createTransaction(new BigDecimal("60000"), TransactionType.INCOME, salary.getId());
        Transaction expense = wallet.createTransaction(new BigDecimal("800"), TransactionType.EXPENSE, food.getId());
        wallet.setBudget(food.getId(), new BigDecimal("4000"));
        assertAmount("59200", wallet.getBalance());
        assertAmount("3200", wallet.getRemainingBudget(food.getId()));

        session.clear();
        assertFalse(session.isAuthenticated());
        assertThrows(IllegalStateException.class, session::requireCurrentUser);
        session.start(authService.login("alice", password));

        assertSame(registered, session.requireCurrentUser());
        Wallet reopenedWallet = session.requireCurrentUser().getWallet();
        assertSame(wallet, reopenedWallet);
        assertEquals(salary.getId(), reopenedWallet.findCategoryByName("Зарплата").orElseThrow().getId());
        assertEquals(food.getId(), reopenedWallet.findCategoryByName("Еда").orElseThrow().getId());
        assertEquals(List.of(income, expense), reopenedWallet.getTransactions());
        assertAmount("4000", reopenedWallet.findBudgetByCategoryId(food.getId()).orElseThrow().getLimit());
        assertAmount("59200", reopenedWallet.getBalance());
        assertAmount("3200", reopenedWallet.getRemainingBudget(food.getId()));
    }

    @Test
    void shouldRejectIncorrectPassword() {
        authService.register("alice", password);
        char[] incorrectPassword = "wrong-password".toCharArray();
        try {
            assertThrows(AuthenticationException.class,
                    () -> session.start(authService.login("alice", incorrectPassword)));

            assertFalse(session.isAuthenticated());
        } finally {
            Arrays.fill(incorrectPassword, '\0');
        }
    }

    @Test
    void shouldRejectUnknownUser() {
        assertThrows(AuthenticationException.class, () -> session.start(authService.login("unknown", password)));

        assertFalse(session.isAuthenticated());
        assertTrue(repository.findByUsername("unknown").isEmpty());
    }

    @Test
    void shouldRejectDuplicateRegistrationIgnoringCase() {
        User original = authService.register("Alice", password);
        char[] otherPassword = "different-password".toCharArray();
        try {
            assertThrows(IllegalArgumentException.class, () -> authService.register("ALICE", otherPassword));

            assertSame(original, repository.findByUsername("alice").orElseThrow());
            assertSame(original, authService.login("ALICE", password));
        } finally {
            Arrays.fill(otherPassword, '\0');
        }
    }

    @Test
    void shouldStoreSaltedHashInsteadOfPlainPassword() {
        authService.register("alice", password);

        String storedHash = repository.findByUsername("alice").orElseThrow().getPasswordHash();
        assertNotEquals(TEST_PASSWORD, storedHash);
        assertTrue(passwordHasher.verify(password, storedHash));
    }

    @Test
    void shouldAuthenticateUsersWithSamePasswordIndependently() {
        User alice = authService.register("alice", password);
        User bob = authService.register("bob", password);

        assertNotEquals(alice.getPasswordHash(), bob.getPasswordHash());
        assertSame(alice, authService.login("alice", password));
        assertSame(bob, authService.login("bob", password));
    }

    @Test
    void shouldIsolateWalletsWhenSwitchingUsers() {
        User alice = authService.register("alice", password);
        User bob = authService.register("bob", password);
        session.start(authService.login("alice", password));
        Wallet alicesWallet = session.requireCurrentUser().getWallet();
        Category alicesFood = alicesWallet.createCategory("Еда", TransactionType.EXPENSE);
        alicesWallet.setBudget(alicesFood.getId(), new BigDecimal("4000"));
        Transaction alicesExpense = alicesWallet.createTransaction(
                new BigDecimal("800"), TransactionType.EXPENSE, alicesFood.getId());
        session.clear();

        session.start(authService.login("bob", password));
        assertSame(bob, session.requireCurrentUser());
        Wallet bobsWallet = session.requireCurrentUser().getWallet();
        assertNotSame(alicesWallet, bobsWallet);
        assertTrue(bobsWallet.getCategories().isEmpty());
        assertTrue(bobsWallet.getBudgets().isEmpty());
        assertTrue(bobsWallet.getTransactions().isEmpty());
        assertAmount("0", bobsWallet.getBalance());

        Category bobsFood = bobsWallet.createCategory("Еда", TransactionType.EXPENSE);
        bobsWallet.setBudget(bobsFood.getId(), new BigDecimal("2000"));
        bobsWallet.createTransaction(new BigDecimal("500"), TransactionType.EXPENSE, bobsFood.getId());
        assertAmount("1500", bobsWallet.getRemainingBudget(bobsFood.getId()));
        session.clear();
        session.start(authService.login("alice", password));

        assertSame(alice, session.requireCurrentUser());
        Wallet reopenedWallet = session.requireCurrentUser().getWallet();
        assertEquals(alicesFood.getId(), reopenedWallet.findCategoryByName("Еда").orElseThrow().getId());
        assertEquals(List.of(alicesExpense), reopenedWallet.getTransactions());
        assertAmount("-800", reopenedWallet.getBalance());
        assertAmount("3200", reopenedWallet.getRemainingBudget(alicesFood.getId()));
    }

    @Test
    void shouldAuthenticateUnicodePassword() {
        char[] unicodePassword = " Пароль🔐 漢字!# ".toCharArray();
        try {
            User registered = authService.register("alice", unicodePassword);

            session.start(authService.login("alice", unicodePassword));

            assertSame(registered, session.requireCurrentUser());
        } finally {
            Arrays.fill(unicodePassword, '\0');
        }
    }

    @Test
    void shouldKeepExistingSessionAfterFailedAuthentication() {
        User alice = authService.register("alice", password);
        char[] bobsPassword = "bobs-password".toCharArray();
        try {
            authService.register("bob", bobsPassword);
            session.start(authService.login("alice", password));

            assertThrows(AuthenticationException.class, () -> session.start(authService.login("bob", password)));

            assertTrue(session.isAuthenticated());
            assertSame(alice, session.requireCurrentUser());
        } finally {
            Arrays.fill(bobsPassword, '\0');
        }
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "Expected amount " + expected + " but was " + actual);
    }
}

package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.exception.AuthenticationException;
import io.github.gratefultolord.finance.core.exception.PasswordHashingException;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {
    private static final String USERNAME = "alice_123";
    private static final String PASSWORD = "example-password";
    private static final String PASSWORD_HASH = "test-password-hash";

    private final UserRepository repository = new InMemoryUserRepository();
    private final StubPasswordHasher hasher = new StubPasswordHasher();
    private final AuthService authService = new AuthService(repository, hasher);

    @Test
    void shouldRejectNullRepository() {
        assertThrows(NullPointerException.class, () -> new AuthService(null, hasher));
    }

    @Test
    void shouldRejectNullPasswordHasher() {
        assertThrows(NullPointerException.class, () -> new AuthService(repository, null));
    }

    @Test
    void shouldCreateAndSaveUserWithNormalizedUsernameAndPasswordHash() {
        User user = authService.register("ALIce_123", PASSWORD.toCharArray());

        assertNotNull(user.getId());
        assertEquals(USERNAME, user.getUsername());
        assertEquals(PASSWORD_HASH, user.getPasswordHash());
        assertSame(user, repository.findById(user.getId()).orElseThrow());
        assertSame(user, repository.findByUsername(USERNAME).orElseThrow());
        assertEquals(1, hasher.hashCalls);
        assertEquals(0, hasher.verifyCalls);
    }

    @Test
    void shouldCreateEmptyWallet() {
        Wallet wallet = authService.register(USERNAME, PASSWORD.toCharArray()).getWallet();

        assertNotNull(wallet.getId());
        assertTrue(wallet.getCategories().isEmpty());
        assertTrue(wallet.getTransactions().isEmpty());
        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRegisterMultipleUsersWithIndependentWallets() {
        User alice = authService.register(USERNAME, PASSWORD.toCharArray());
        User bob = authService.register("bob", PASSWORD.toCharArray());

        Wallet alicesWallet = alice.getWallet();
        Category category = alicesWallet.createCategory("Еда", TransactionType.EXPENSE);
        alicesWallet.setBudget(category.getId(), BigDecimal.TEN);
        alicesWallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        assertSame(alice, repository.findByUsername(USERNAME).orElseThrow());
        assertSame(bob, repository.findByUsername("bob").orElseThrow());
        assertNotEquals(alice.getId(), bob.getId());
        Wallet bobsWallet = bob.getWallet();
        assertNotSame(alicesWallet, bobsWallet);
        assertNotEquals(alicesWallet.getId(), bobsWallet.getId());
        assertTrue(bobsWallet.getCategories().isEmpty());
        assertTrue(bobsWallet.getTransactions().isEmpty());
        assertTrue(bobsWallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectNullUsernameBeforeHashing() {
        assertThrows(NullPointerException.class, () -> authService.register(null, PASSWORD.toCharArray()));

        assertEquals(0, hasher.hashCalls);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", " alice ", "alice@123", "пользователь"})
    void shouldRejectInvalidUsernameBeforeHashing(String username) {
        assertThrows(IllegalArgumentException.class, () -> authService.register(username, PASSWORD.toCharArray()));

        assertEquals(0, hasher.hashCalls);
    }

    @Test
    void shouldRejectNullPasswordBeforeHashing() {
        assertThrows(NullPointerException.class, () -> authService.register(USERNAME, null));

        assertEquals(0, hasher.hashCalls);
        assertTrue(repository.findByUsername(USERNAME).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 7, 129})
    void shouldRejectOutOfRangePasswordLengthBeforeHashing(int length) {
        char[] password = "a".repeat(length).toCharArray();

        assertThrows(IllegalArgumentException.class, () -> authService.register(USERNAME, password));

        assertEquals(0, hasher.hashCalls);
        assertTrue(repository.findByUsername(USERNAME).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 128})
    void shouldAcceptPasswordLengthAtBoundaries(int length) {
        char[] password = "a".repeat(length).toCharArray();

        User user = authService.register(USERNAME, password);

        assertSame(user, repository.findByUsername(USERNAME).orElseThrow());
        assertArrayEquals("a".repeat(length).toCharArray(), hasher.lastPassword);
    }

    @ParameterizedTest
    @ValueSource(strings = {" Пароль🔐!# ", "🔐🔐🔐🔐"})
    void shouldHashUnicodeAndSpecialCharactersWithoutChangingPassword(String value) {
        char[] password = value.toCharArray();
        char[] original = password.clone();

        authService.register(USERNAME, password);

        assertArrayEquals(original, hasher.lastPassword);
        assertArrayEquals(original, password);
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice_123", "ALICE_123"})
    void shouldRejectDuplicateUsernameBeforeHashing(String username) {
        User original = User.create(USERNAME, PASSWORD_HASH);
        repository.save(original);

        assertThrows(IllegalArgumentException.class, () -> authService.register(username, PASSWORD.toCharArray()));

        assertEquals(0, hasher.hashCalls);
        assertSame(original, repository.findByUsername(USERNAME).orElseThrow());
    }

    @Test
    void shouldPropagateHashingFailureWithoutSavingUserOrChangingExistingState() {
        User original = authService.register(USERNAME, PASSWORD.toCharArray());
        Wallet wallet = original.getWallet();
        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());
        FailingPasswordHasher failingHasher = new FailingPasswordHasher();
        AuthService failingService = new AuthService(repository, failingHasher);
        char[] password = PASSWORD.toCharArray();
        char[] originalPassword = password.clone();

        PasswordHashingException exception = assertThrows(PasswordHashingException.class,
                () -> failingService.register("bob", password));

        assertSame(failingHasher.failure, exception);
        assertTrue(repository.findByUsername("bob").isEmpty());
        assertSame(original, repository.findByUsername(USERNAME).orElseThrow());
        assertSame(original, repository.findById(original.getId()).orElseThrow());
        assertEquals(List.of(transaction), original.getWallet().getTransactions());
        assertArrayEquals(originalPassword, password);
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice_123", "ALIce_123"})
    void shouldReturnRegisteredUserAndVerifyStoredHash(String username) {
        User registered = User.create(USERNAME, "stored-account-hash");
        repository.save(registered);
        hasher.verificationResult = true;
        char[] password = " Пароль🔐! ".toCharArray();
        char[] expectedPassword = password.clone();

        User authenticated = authService.login(username, password);

        assertSame(registered, authenticated);
        assertEquals(1, hasher.verifyCalls);
        assertEquals(0, hasher.hashCalls);
        assertArrayEquals(expectedPassword, hasher.lastVerifiedPassword);
        assertEquals(registered.getPasswordHash(), hasher.lastVerifiedHash);
        assertArrayEquals(expectedPassword, password);
    }

    @Test
    void shouldKeepExistingWalletAndItsStateOnSuccessfulLogin() {
        User registered = User.create(USERNAME, PASSWORD_HASH);
        repository.save(registered);
        hasher.verificationResult = true;
        Wallet wallet = registered.getWallet();
        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        wallet.setBudget(category.getId(), BigDecimal.TEN);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        Wallet authenticatedWallet = authService.login(USERNAME, PASSWORD.toCharArray()).getWallet();

        assertSame(wallet, authenticatedWallet);
        assertEquals(category.getId(), authenticatedWallet.findCategoryByName("Еда").orElseThrow().getId());
        assertEquals(List.of(transaction), authenticatedWallet.getTransactions());
        assertEquals(BigDecimal.TEN, authenticatedWallet.findBudgetByCategoryId(category.getId()).orElseThrow().getLimit());
    }

    @Test
    void shouldRejectUnknownUsernameWithoutVerifyingAndUseSameMessageForWrongPassword() {
        repository.save(User.create(USERNAME, PASSWORD_HASH));

        AuthenticationException unknownUser = assertThrows(AuthenticationException.class,
                () -> authService.login("unknown_user", PASSWORD.toCharArray()));
        assertEquals(0, hasher.verifyCalls);

        hasher.verificationResult = false;
        AuthenticationException wrongPassword = assertThrows(AuthenticationException.class,
                () -> authService.login(USERNAME, "wrong-password".toCharArray()));

        assertEquals("Invalid username or password", unknownUser.getMessage());
        assertEquals(unknownUser.getMessage(), wrongPassword.getMessage());
        assertEquals(1, hasher.verifyCalls);
        assertEquals(0, hasher.hashCalls);
    }

    @Test
    void shouldRejectNullUsernameForLogin() {
        assertThrows(NullPointerException.class, () -> authService.login(null, PASSWORD.toCharArray()));

        assertEquals(0, hasher.verifyCalls);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", " alice_123 ", "alice@123"})
    void shouldRejectInvalidUsernameForLogin(String username) {
        assertThrows(IllegalArgumentException.class, () -> authService.login(username, PASSWORD.toCharArray()));

        assertEquals(0, hasher.verifyCalls);
    }

    @Test
    void shouldRejectNullPasswordBeforeLookingUpUser() {
        UserRepository unusedRepository = new UserRepository() {
            @Override
            public List<User> findAll() {
                throw new AssertionError("repository must not be called");
            }

            @Override
            public void save(User user) {
                throw new AssertionError("Unexpected save");
            }

            @Override
            public Optional<User> findById(UUID id) {
                throw new AssertionError("Unexpected lookup by ID");
            }

            @Override
            public Optional<User> findByUsername(String username) {
                throw new AssertionError("Unexpected lookup by username");
            }
        };
        AuthService service = new AuthService(unusedRepository, hasher);

        assertThrows(NullPointerException.class, () -> service.login(USERNAME, null));

        assertEquals(0, hasher.verifyCalls);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 7, 129})
    void shouldVerifyPasswordsOutsideRegistrationLengthLimits(int length) {
        User registered = User.create(USERNAME, PASSWORD_HASH);
        repository.save(registered);
        hasher.verificationResult = true;
        char[] password = "x".repeat(length).toCharArray();

        User authenticated = authService.login(USERNAME, password);

        assertSame(registered, authenticated);
        assertArrayEquals(password, hasher.lastVerifiedPassword);
        assertEquals(1, hasher.verifyCalls);
        assertEquals(0, hasher.hashCalls);
    }

    @Test
    void shouldPropagateCryptographicFailureDuringLogin() {
        repository.save(User.create(USERNAME, PASSWORD_HASH));
        PasswordHashingException failure = new PasswordHashingException("test verification failure");
        AuthService service = new AuthService(repository, new FailingVerificationPasswordHasher(failure));

        PasswordHashingException thrown = assertThrows(PasswordHashingException.class,
                () -> service.login(USERNAME, PASSWORD.toCharArray()));

        assertSame(failure, thrown);
    }

    @Test
    void shouldPropagateMalformedHashErrorDuringLogin() {
        repository.save(User.create(USERNAME, "malformed-hash"));
        IllegalArgumentException failure = new IllegalArgumentException("test malformed hash");
        AuthService service = new AuthService(repository, new FailingVerificationPasswordHasher(failure));

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> service.login(USERNAME, PASSWORD.toCharArray()));

        assertSame(failure, thrown);
    }

    @Test
    void shouldPreserveWalletAndInputPasswordOnRejectedLogin() {
        User registered = User.create(USERNAME, PASSWORD_HASH);
        repository.save(registered);
        hasher.verificationResult = false;
        Wallet wallet = registered.getWallet();
        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        wallet.setBudget(category.getId(), BigDecimal.TEN);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());
        char[] password = "wrong-password".toCharArray();
        char[] expectedPassword = password.clone();

        assertThrows(AuthenticationException.class, () -> authService.login(USERNAME, password));

        assertArrayEquals(expectedPassword, password);
        assertArrayEquals(expectedPassword, hasher.lastVerifiedPassword);
        assertSame(registered, repository.findByUsername(USERNAME).orElseThrow());
        assertSame(wallet, registered.getWallet());
        assertEquals(category.getId(), wallet.findCategoryByName("Еда").orElseThrow().getId());
        assertEquals(List.of(transaction), wallet.getTransactions());
        assertEquals(BigDecimal.TEN, wallet.findBudgetByCategoryId(category.getId()).orElseThrow().getLimit());
    }

    private static final class StubPasswordHasher implements PasswordHasher {
        private int hashCalls;
        private char[] lastPassword;
        private int verifyCalls;
        private char[] lastVerifiedPassword;
        private String lastVerifiedHash;
        private boolean verificationResult;

        @Override
        public String hash(char[] password) {
            hashCalls++;
            lastPassword = password.clone();
            return PASSWORD_HASH;
        }

        @Override
        public boolean verify(char[] password, String encodedHash) {
            verifyCalls++;
            lastVerifiedPassword = password.clone();
            lastVerifiedHash = encodedHash;
            return verificationResult;
        }
    }

    private static final class FailingPasswordHasher implements PasswordHasher {
        private final PasswordHashingException failure = new PasswordHashingException("test hashing failure");

        @Override
        public String hash(char[] password) {
            throw failure;
        }

        @Override
        public boolean verify(char[] password, String encodedHash) {
            throw new AssertionError("Registration must not verify passwords");
        }
    }

    private static final class FailingVerificationPasswordHasher implements PasswordHasher {
        private final RuntimeException failure;

        private FailingVerificationPasswordHasher(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public String hash(char[] password) {
            throw new AssertionError("Login must not hash a new password");
        }

        @Override
        public boolean verify(char[] password, String encodedHash) {
            throw failure;
        }
    }
}

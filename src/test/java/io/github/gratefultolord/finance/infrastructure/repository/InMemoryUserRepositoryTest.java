package io.github.gratefultolord.finance.infrastructure.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.UserRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryUserRepositoryTest {
    private static final UUID ALICE_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID BOB_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID WALLET_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final String PASSWORD_HASH = "example-hash";

    private final UserRepository repository = new InMemoryUserRepository();

    @Test
    void shouldReturnUnmodifiableSnapshotInUsernameOrderWithOriginalUsers() {
        assertEquals(List.of(), repository.findAll());
        User bob = User.create("Bob", "test-hash");
        User alice = User.create("Alice", "test-hash");
        repository.save(bob);
        repository.save(alice);
        List<User> snapshot = repository.findAll();
        assertEquals(List.of(alice, bob), snapshot);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.removeFirst());

        User carol = User.create("Carol", "test-hash");
        repository.save(carol);
        assertEquals(List.of(alice, bob), snapshot);
        assertEquals(List.of(alice, bob, carol), repository.findAll());
        assertSame(alice.getWallet(), snapshot.getFirst().getWallet());
    }

    @Test
    void shouldSaveUserAndFindOriginalByIdAndUsername() {
        User alice = new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID));

        repository.save(alice);

        assertSame(alice, repository.findById(ALICE_ID).orElseThrow());
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
    }

    @Test
    void shouldSaveMultipleUsers() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);

        repository.save(alice);
        repository.save(bob);

        assertSame(alice, repository.findById(alice.getId()).orElseThrow());
        assertSame(bob, repository.findById(bob.getId()).orElseThrow());
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
        assertSame(bob, repository.findByUsername("bob").orElseThrow());
    }

    @Test
    void shouldRejectNullUser() {
        assertThrows(NullPointerException.class, () -> repository.save(null));
    }

    @Test
    void shouldRejectDuplicateUserIdWithoutReservingUsernameOrWallet() {
        User alice = new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID));
        Wallet bobsWallet = Wallet.create();
        User duplicate = new User(ALICE_ID, "bob", PASSWORD_HASH, bobsWallet);
        repository.save(alice);

        assertThrows(IllegalArgumentException.class, () -> repository.save(duplicate));

        assertSame(alice, repository.findById(ALICE_ID).orElseThrow());
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
        assertTrue(repository.findByUsername("bob").isEmpty());

        User bob = new User(BOB_ID, "bob", PASSWORD_HASH, bobsWallet);
        repository.save(bob);
        assertSame(bob, repository.findByUsername("bob").orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice", "aLiCe"})
    void shouldRejectDuplicateUsernameWithoutReservingUserIdOrWallet(String username) {
        User alice = new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID));
        Wallet bobsWallet = Wallet.create();
        User duplicate = new User(BOB_ID, username, PASSWORD_HASH, bobsWallet);
        repository.save(alice);

        assertThrows(IllegalArgumentException.class, () -> repository.save(duplicate));

        assertSame(alice, repository.findById(ALICE_ID).orElseThrow());
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
        assertTrue(repository.findById(BOB_ID).isEmpty());

        User bob = new User(BOB_ID, "bob", PASSWORD_HASH, bobsWallet);
        repository.save(bob);
        assertSame(bob, repository.findById(BOB_ID).orElseThrow());
    }

    @ParameterizedTest(name = "same wallet instance: {0}")
    @ValueSource(booleans = {true, false})
    void shouldRejectDuplicateWalletIdWithoutReservingUserIdOrUsername(boolean sameWalletInstance) {
        Wallet alicesWallet = new Wallet(WALLET_ID);
        Wallet conflictingWallet = sameWalletInstance ? alicesWallet : new Wallet(WALLET_ID);
        User alice = new User(ALICE_ID, "alice", PASSWORD_HASH, alicesWallet);
        User conflict = new User(BOB_ID, "bob", PASSWORD_HASH, conflictingWallet);
        repository.save(alice);

        assertThrows(IllegalArgumentException.class, () -> repository.save(conflict));

        assertSame(alice, repository.findById(ALICE_ID).orElseThrow());
        assertSame(alice, repository.findByUsername("alice").orElseThrow());
        assertTrue(repository.findById(BOB_ID).isEmpty());
        assertTrue(repository.findByUsername("bob").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> repository.save(conflict));

        User bob = new User(BOB_ID, "bob", PASSWORD_HASH, Wallet.create());
        repository.save(bob);
        assertSame(bob, repository.findById(BOB_ID).orElseThrow());
        assertSame(bob, repository.findByUsername("bob").orElseThrow());
    }

    @Test
    void shouldReturnEmptyForUnknownId() {
        repository.save(new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID)));

        assertTrue(repository.findById(BOB_ID).isEmpty());
    }

    @Test
    void shouldFindUserIgnoringUsernameCase() {
        User user = User.create("Alice_1", PASSWORD_HASH);
        repository.save(user);

        assertSame(user, repository.findByUsername("ALICE_1").orElseThrow());
    }

    @Test
    void shouldReturnEmptyForUnknownUsername() {
        repository.save(User.create("alice", PASSWORD_HASH));

        assertTrue(repository.findByUsername("bob").isEmpty());
    }

    @Test
    void shouldRejectNullIdWhenSearching() {
        assertThrows(NullPointerException.class, () -> repository.findById(null));
    }

    @Test
    void shouldRejectNullUsernameWhenSearchingOrCheckingExistence() {
        assertThrows(NullPointerException.class, () -> repository.findByUsername(null));
        assertThrows(NullPointerException.class, () -> repository.existsByUsername(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " alice ", "user@123", "ab"})
    void shouldRejectInvalidUsernameWhenSearchingOrCheckingExistence(String username) {
        repository.save(User.create("alice", PASSWORD_HASH));

        assertThrows(IllegalArgumentException.class, () -> repository.findByUsername(username));
        assertThrows(IllegalArgumentException.class, () -> repository.existsByUsername(username));
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice", "ALICE"})
    void shouldConfirmRegisteredUsernameExists(String username) {
        repository.save(User.create("alice", PASSWORD_HASH));

        assertTrue(repository.existsByUsername(username));
    }

    @Test
    void shouldReportUnknownUsernameDoesNotExist() {
        repository.save(User.create("alice", PASSWORD_HASH));

        assertFalse(repository.existsByUsername("bob"));
    }

    @Test
    void shouldExposeWalletChangesOnSubsequentLookup() {
        User alice = User.create("alice", PASSWORD_HASH);
        repository.save(alice);
        Wallet wallet = repository.findByUsername("alice").orElseThrow().getWallet();

        Category category = wallet.createCategory("Еда", TransactionType.EXPENSE);
        wallet.setBudget(category.getId(), BigDecimal.TEN);
        Transaction transaction = wallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        Wallet found = repository.findById(alice.getId()).orElseThrow().getWallet();
        assertSame(wallet, found);
        assertEquals(List.of(transaction), found.getTransactions());
        assertEquals(0, new BigDecimal("9").compareTo(found.getRemainingBudget(category.getId())));
    }

    @Test
    void shouldKeepWalletsOfDifferentUsersIndependent() {
        repository.save(User.create("alice", PASSWORD_HASH));
        repository.save(User.create("bob", PASSWORD_HASH));
        Wallet alicesWallet = repository.findByUsername("alice").orElseThrow().getWallet();
        Wallet bobsWallet = repository.findByUsername("bob").orElseThrow().getWallet();

        Category category = alicesWallet.createCategory("Еда", TransactionType.EXPENSE);
        alicesWallet.setBudget(category.getId(), BigDecimal.TEN);
        alicesWallet.createTransaction(BigDecimal.ONE, TransactionType.EXPENSE, category.getId());

        assertTrue(bobsWallet.getCategories().isEmpty());
        assertTrue(bobsWallet.getBudgets().isEmpty());
        assertTrue(bobsWallet.getTransactions().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(bobsWallet.getBalance()));
    }

    @Test
    void shouldKeepRepositoryInstancesIndependent() {
        UserRepository anotherRepository = new InMemoryUserRepository();
        User first = new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID));
        User second = new User(ALICE_ID, "alice", PASSWORD_HASH, new Wallet(WALLET_ID));
        repository.save(first);

        assertTrue(anotherRepository.findById(ALICE_ID).isEmpty());
        assertFalse(anotherRepository.existsByUsername("alice"));

        anotherRepository.save(second);

        assertSame(first, repository.findByUsername("alice").orElseThrow());
        assertSame(second, anotherRepository.findByUsername("alice").orElseThrow());
    }
}

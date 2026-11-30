package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.application.dto.TransferResult;
import io.github.gratefultolord.finance.application.exception.TransferException;
import io.github.gratefultolord.finance.application.exception.TransferException.Reason;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;

import static io.github.gratefultolord.finance.core.model.TransactionType.EXPENSE;
import static io.github.gratefultolord.finance.core.model.TransactionType.INCOME;
import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.ZERO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferServiceTest {
    private static final String OUTGOING = "Исходящие переводы";
    private static final String INCOMING = "Входящие переводы";

    private final InMemoryUserRepository repository = new InMemoryUserRepository();
    private final UserSession session = new UserSession();
    private final User alice = User.create("Alice", "test-hash-alice");
    private final User bob = User.create("Bob", "test-hash-bob");
    private final User carol = User.create("Carol", "test-hash-carol");
    private final TransferService service = new TransferService(session, repository, wallet -> { });

    @BeforeEach
    void prepareAccounts() {
        for (User user : List.of(alice, bob, carol)) {
            repository.save(user);
            Wallet wallet = user.getWallet();
            Category salary = wallet.createCategory("Зарплата", INCOME);
            Category bills = wallet.createCategory("Счета", EXPENSE);
            wallet.createTransaction(amount(user == alice ? "5000.00" : "1000.00"), INCOME, salary.getId());
            wallet.setBudget(bills.getId(), amount("80.00"));
        }
        session.start(alice);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1500.125", "0.123456789012345678901234500", "1.5E+3", "1500.12500"})
    void shouldDebitAndCreditTheSameExactAmountWithOneTimeAndDistinctIds(String value) {
        BigDecimal exact = amount(value);
        Wallet sender = alice.getWallet();
        Wallet recipient = bob.getWallet();
        BigDecimal total = sender.getBalance().add(recipient.getBalance());
        var beforeSender = state(sender);
        var beforeRecipient = state(recipient);
        var beforeCarol = state(carol.getWallet());

        TransferResult result = service.transfer("BoB", exact);

        assertEquals("alice", result.senderUsername());
        assertEquals("bob", result.recipientUsername());
        assertEquals(exact, result.amount());
        assertEquals(amount("5000.00").subtract(exact), result.senderBalance());
        assertEquals(result.senderBalance(), sender.getBalance());
        assertEquals(amount("1000.00").add(exact), recipient.getBalance());
        assertEquals(0, total.compareTo(sender.getBalance().add(recipient.getBalance())));
        assertEquals(2, sender.getTransactions().size());
        assertEquals(2, recipient.getTransactions().size());
        assertLeg(sender, sender.getTransactions().getLast(), OUTGOING, EXPENSE, result.outgoingTransactionId(), result);
        assertLeg(recipient, recipient.getTransactions().getLast(), INCOMING, INCOME, result.incomingTransactionId(), result);
        assertNotEquals(result.outgoingTransactionId(), result.incomingTransactionId());
        assertOriginalData(beforeSender, sender);
        assertOriginalData(beforeRecipient, recipient);
        assertEquals(beforeCarol, state(carol.getWallet()));
        assertSame(alice, repository.findById(alice.getId()).orElseThrow());
        assertSame(bob, repository.findById(bob.getId()).orElseThrow());
        assertSame(sender, alice.getWallet());
        assertSame(recipient, bob.getWallet());
        assertSame(alice, session.requireCurrentUser());
    }

    @ParameterizedTest
    @MethodSource("invalidTransfers")
    void shouldRejectInvalidRequestsWithoutChangingEitherWallet(String recipient, BigDecimal payment, Reason reason) {
        assertRejectedWithoutChanges(service, recipient, payment, reason);
    }

    private static Stream<Arguments> invalidTransfers() {
        return Stream.of(
                Arguments.of("ghost", ONE, Reason.RECIPIENT_NOT_FOUND),
                Arguments.of("bad name", ONE, Reason.INVALID_USERNAME),
                Arguments.of(" bob ", ONE, Reason.INVALID_USERNAME),
                Arguments.of(null, ONE, Reason.INVALID_USERNAME),
                Arguments.of("alice", ONE, Reason.SELF_TRANSFER),
                Arguments.of("ALICE", ONE, Reason.SELF_TRANSFER),
                Arguments.of("bob", amount("5000.00001"), Reason.INSUFFICIENT_FUNDS),
                Arguments.of("bob", null, Reason.INVALID_AMOUNT),
                Arguments.of("bob", amount("0.00"), Reason.INVALID_AMOUNT),
                Arguments.of("bob", amount("-1.50"), Reason.INVALID_AMOUNT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"5000.00", "5100.00"})
    void shouldRejectPositiveTransferFromZeroOrNegativeBalance(String expense) {
        addExpense(alice, expense);
        assertRejectedWithoutChanges(service, "bob", ONE, Reason.INSUFFICIENT_FUNDS);
    }

    @Test
    void shouldAllowFullBalanceAndCreditARecipientWithNegativeBalance() {
        addExpense(bob, "1200.00");

        TransferResult result = service.transfer("bob", amount("5000.00"));

        assertEquals(amount("0.00"), result.senderBalance());
        assertEquals(amount("4800.00"), bob.getWallet().getBalance());
        assertRejectedWithoutChanges(service, "bob", ONE, Reason.INSUFFICIENT_FUNDS);
    }

    @Test
    void shouldRejectWithoutAnActiveSessionWithoutChangingWallets() {
        session.clear();
        var before = state(alice.getWallet());
        var recipient = state(bob.getWallet());
        assertThrows(IllegalStateException.class, () -> service.transfer("bob", ONE));
        assertEquals(before, state(alice.getWallet()));
        assertEquals(recipient, state(bob.getWallet()));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void shouldReuseCompatibleCategoriesAcrossGapsAndKeepConflictingCategoriesIntact() {
        Wallet sender = alice.getWallet();
        Wallet recipient = bob.getWallet();
        var firstConflict = sender.createCategory("ИСХОДЯЩИЕ ПЕРЕВОДЫ", INCOME);
        var secondConflict = sender.createCategory(OUTGOING + " (2)", INCOME);
        var compatible = sender.createCategory(OUTGOING + " (5)", EXPENSE);
        var recipientConflict = recipient.createCategory(INCOMING, EXPENSE);
        recipient.setBudget(recipientConflict.getId(), amount("70.00"));
        recipient.createCategory(INCOMING + " (2)", EXPENSE);

        service.transfer("bob", amount("80.00"));
        service.transfer("bob", amount("50.00"));

        assertEquals(compatible.getId(), sender.getTransactions().getLast().getCategoryId());
        assertEquals(INCOME, sender.findCategoryById(firstConflict.getId()).orElseThrow().getType());
        assertEquals(INCOME, sender.findCategoryById(secondConflict.getId()).orElseThrow().getType());
        assertTrue(sender.findCategoryByName(OUTGOING + " (3)").isEmpty());
        UUID incoming = recipient.findCategoryByName(INCOMING + " (3)").orElseThrow().getId();
        assertEquals(List.of(incoming, incoming),
                recipient.getTransactions().subList(1, 3).stream().map(Transaction::getCategoryId).toList());
        assertEquals(amount("70.00"), recipient.getRemainingBudget(recipientConflict.getId()));
        assertEquals(EXPENSE, recipient.findCategoryById(recipientConflict.getId()).orElseThrow().getType());
    }

    @Test
    void shouldReuseCreatedCategoriesAndAllowReturnTransferInAnotherSession() {
        service.transfer("bob", amount("75.00"));
        service.transfer("bob", amount("25.00"));
        Wallet sender = alice.getWallet();
        Wallet recipient = bob.getWallet();
        assertEquals(sender.getTransactions().get(1).getCategoryId(), sender.getTransactions().getLast().getCategoryId());
        assertEquals(recipient.getTransactions().get(1).getCategoryId(), recipient.getTransactions().getLast().getCategoryId());
        session.clear();
        session.start(bob);
        TransferResult reverse = service.transfer("ALICE", amount("10.00"));

        assertEquals("bob", reverse.senderUsername());
        assertEquals("alice", reverse.recipientUsername());
        assertEquals(amount("4910.00"), sender.getBalance());
        assertEquals(amount("1090.00"), recipient.getBalance());
        assertSame(bob, session.requireCurrentUser());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void shouldValidateDetachedWalletsBeforeAnyChangeAndRejectFailureOnEitherSide(int failAt) {
        var calls = new ArrayList<UUID>();
        var beforeSender = state(alice.getWallet());
        var beforeRecipient = state(bob.getWallet());
        TransferService limited = new TransferService(session, repository, candidate -> {
            assertEquals(beforeSender, state(alice.getWallet()));
            assertEquals(beforeRecipient, state(bob.getWallet()));
            assertNotSame(alice.getWallet(), candidate);
            assertNotSame(bob.getWallet(), candidate);
            assertEquals(2, candidate.getTransactions().size());
            calls.add(candidate.getId());
            if (calls.size() == failAt) {
                throw new StorageException("controlled serialization rejection");
            }
        });

        assertRejectedWithoutChanges(limited, "bob", amount("75.00"), Reason.STORAGE_LIMIT);
        assertEquals(List.of(alice.getWallet().getId(), bob.getWallet().getId()).subList(0, failAt), calls);
    }

    @Test
    void shouldRequireDependenciesAndRejectInconsistentResults() {
        assertThrows(NullPointerException.class, () -> new TransferService(null, repository, wallet -> { }));
        assertThrows(NullPointerException.class, () -> new TransferService(session, null, wallet -> { }));
        assertThrows(NullPointerException.class, () -> new TransferService(session, repository, null));
        TransferResult result = service.transfer("bob", ONE);
        var outgoing = result.outgoingTransactionId();
        var incoming = result.incomingTransactionId();
        var at = result.createdAt();
        assertThrows(IllegalArgumentException.class, () -> new TransferResult("alice", "ALICE", ONE, outgoing, incoming, at, ZERO));
        assertThrows(IllegalArgumentException.class, () -> new TransferResult("alice", "bob", ONE, outgoing, outgoing, at, ZERO));
        assertThrows(IllegalArgumentException.class, () -> new TransferResult("alice", "bob", ZERO, outgoing, incoming, at, ZERO));
        assertThrows(IllegalArgumentException.class, () -> new TransferResult("alice", "bob", ONE, outgoing, incoming, at, ONE.negate()));
        assertThrows(NullPointerException.class, () -> new TransferResult("alice", "bob", ONE, outgoing, incoming, null, ZERO));
    }

    private void assertRejectedWithoutChanges(TransferService transfer, String username, BigDecimal amount, Reason expected) {
        var sender = state(alice.getWallet());
        var recipient = state(bob.getWallet());
        var third = state(carol.getWallet());

        assertEquals(expected, assertThrows(TransferException.class, () -> transfer.transfer(username, amount)).reason());
        assertEquals(sender, state(alice.getWallet()));
        assertEquals(recipient, state(bob.getWallet()));
        assertEquals(third, state(carol.getWallet()));
        assertSame(alice, session.requireCurrentUser());
    }

    private static void assertLeg(Wallet wallet, Transaction transaction, String categoryName, TransactionType type,
                                  UUID id, TransferResult result) {
        assertEquals(id, transaction.getId());
        assertEquals(result.amount(), transaction.getAmount());
        assertEquals(result.createdAt(), transaction.getCreatedAt());
        assertEquals(type, transaction.getType());
        assertEquals(wallet.findCategoryByName(categoryName).orElseThrow().getId(), transaction.getCategoryId());
    }

    private static void assertOriginalData(WalletState before, Wallet wallet) {
        WalletState after = state(wallet);
        assertEquals(before.id(), after.id());
        assertEquals(before.transactions(), after.transactions().subList(0, before.transactions().size()));
        assertEquals(before.budgets(), after.budgets());
        assertTrue(after.categories().entrySet().containsAll(before.categories().entrySet()));
    }

    private static void addExpense(User user, String expense) {
        Wallet wallet = user.getWallet();
        wallet.createTransaction(amount(expense), EXPENSE, wallet.findCategoryByName("Счета").orElseThrow().getId());
    }

    private static WalletState state(Wallet wallet) {
        var categories = wallet.getCategories().values().stream().collect(Collectors.toMap(Category::getId,
                category -> new CategoryState(category.getName(), category.getType())));
        var budgets = wallet.getBudgets().values().stream().collect(Collectors.toMap(Budget::getCategoryId, Budget::getLimit));
        return new WalletState(wallet.getId(), wallet.getBalance(), wallet.getTransactions(), categories, budgets);
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
    }

    private record CategoryState(String name, TransactionType type) { }

    private record WalletState(UUID id, BigDecimal balance, List<Transaction> transactions, Map<UUID, CategoryState> categories,
                               Map<UUID, BigDecimal> budgets) { }
}

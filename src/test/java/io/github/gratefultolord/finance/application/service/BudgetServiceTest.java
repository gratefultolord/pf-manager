package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BudgetDto;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetServiceTest {
    private static final String PASSWORD_HASH = "example-hash";
    private static final String FOOD = "Еда";
    private static final String SALARY = "Зарплата";
    private static final String TRANSPORT = "Транспорт";
    private static final UUID FOOD_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final BigDecimal LIMIT = new BigDecimal("4000");
    private static final BigDecimal UPDATED_LIMIT = new BigDecimal("6000");
    private static final BigDecimal SPENT = new BigDecimal("800");

    private final UserSession session = new UserSession();
    private final BudgetService service = new BudgetService(session);

    @Test
    void shouldRejectNullSession() {
        assertThrows(NullPointerException.class, () -> new BudgetService(null));
    }

    @Test
    void shouldCreateBudgetForExpenseCategory() {
        Wallet wallet = startSession();

        BudgetDto budget = service.setBudget(FOOD, LIMIT);

        assertEquals(new BudgetDto(FOOD_ID, LIMIT), budget);
        assertStoredBudget(wallet, LIMIT);
    }

    @Test
    void shouldUpdateExistingBudgetWithoutReplacingCategoryOrTransactions() {
        Wallet wallet = startSession();
        BudgetDto before = service.setBudget(FOOD, LIMIT);
        Transaction expense = wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        BudgetDto after = service.setBudget(FOOD, UPDATED_LIMIT);

        assertEquals(new BudgetDto(FOOD_ID, LIMIT), before);
        assertEquals(new BudgetDto(FOOD_ID, UPDATED_LIMIT), after);
        assertEquals(FOOD_ID, wallet.findCategoryByName(FOOD).orElseThrow().getId());
        assertEquals(List.of(expense), wallet.getTransactions());
        assertStoredBudget(wallet, UPDATED_LIMIT);
    }

    @Test
    void shouldKeepOneBudgetWhenSettingSameLimitRepeatedly() {
        Wallet wallet = startSession();

        BudgetDto first = service.setBudget(FOOD, LIMIT);
        BudgetDto second = service.setBudget(FOOD, LIMIT);
        BudgetDto third = service.setBudget(FOOD, LIMIT);

        assertEquals(new BudgetDto(FOOD_ID, LIMIT), first);
        assertEquals(first, second);
        assertEquals(first, third);
        assertStoredBudget(wallet, LIMIT);
    }

    @Test
    void shouldAllowReducingLimitBelowSpentAmount() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, LIMIT);
        Transaction expense = wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        BigDecimal reducedLimit = new BigDecimal("500");

        BudgetDto updated = service.setBudget(FOOD, reducedLimit);

        assertEquals(new BudgetDto(FOOD_ID, reducedLimit), updated);
        assertStoredBudget(wallet, reducedLimit);
        assertEquals(SPENT, wallet.getSpentAmount(FOOD_ID));
        assertEquals(new BigDecimal("-300"), wallet.getRemainingBudget(FOOD_ID));
        assertEquals(List.of(expense), wallet.getTransactions());
    }

    @Test
    void shouldKeepFractionalLimitAndScale() {
        Wallet wallet = startSession();
        BigDecimal limit = new BigDecimal("4000.12300");

        BudgetDto budget = service.setBudget(FOOD, limit);

        assertEquals(new BudgetDto(FOOD_ID, limit), budget);
        assertStoredBudget(wallet, limit);
    }

    @Test
    void shouldResolveCategoryIgnoringCaseAndWhitespaceWhenSettingBudget() {
        Wallet wallet = startSession();

        BudgetDto budget = service.setBudget(" \t еДА  ", LIMIT);

        assertEquals(new BudgetDto(FOOD_ID, LIMIT), budget);
        assertStoredBudget(wallet, LIMIT);
    }

    @Test
    void shouldRejectSettingBudgetForIncomeCategory() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);

        assertThrows(IllegalArgumentException.class, () -> service.setBudget(SALARY, LIMIT));

        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectSettingBudgetForMissingCategory() {
        Wallet wallet = startSession();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.setBudget(TRANSPORT, LIMIT));

        assertEquals("Category not found: " + TRANSPORT, exception.getMessage());
        assertTrue(wallet.getBudgets().isEmpty());
        assertTrue(wallet.findCategoryByName(TRANSPORT).isEmpty());
    }

    @Test
    void shouldRejectNullCategoryName() {
        startSession();

        assertThrows(NullPointerException.class, () -> service.setBudget(null, LIMIT));
        assertThrows(NullPointerException.class, () -> service.findBudgetByCategoryName(null));
    }

    @Test
    void shouldRejectEmptyAndWhitespaceOnlyCategoryNames() {
        startSession();

        assertThrows(IllegalArgumentException.class, () -> service.setBudget("", LIMIT));
        assertThrows(IllegalArgumentException.class, () -> service.setBudget(" \t ", LIMIT));
        assertThrows(IllegalArgumentException.class, () -> service.findBudgetByCategoryName(""));
        assertThrows(IllegalArgumentException.class, () -> service.findBudgetByCategoryName(" \t "));
    }

    @Test
    void shouldRejectNullLimit() {
        Wallet wallet = startSession();

        assertThrows(NullPointerException.class, () -> service.setBudget(FOOD, null));

        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectZeroLimit() {
        Wallet wallet = startSession();

        assertThrows(IllegalArgumentException.class, () -> service.setBudget(FOOD, new BigDecimal("0.00")));

        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldRejectNegativeLimit() {
        Wallet wallet = startSession();

        assertThrows(IllegalArgumentException.class, () -> service.setBudget(FOOD, new BigDecimal("-0.01")));

        assertTrue(wallet.getBudgets().isEmpty());
    }

    @Test
    void shouldFindExistingBudget() {
        Wallet wallet = startSession();
        wallet.setBudget(FOOD_ID, LIMIT);

        assertEquals(Optional.of(new BudgetDto(FOOD_ID, LIMIT)), service.findBudgetByCategoryName(FOOD));
    }

    @Test
    void shouldFindUpdatedBudget() {
        startSession();
        service.setBudget(FOOD, LIMIT);
        assertEquals(Optional.of(new BudgetDto(FOOD_ID, LIMIT)), service.findBudgetByCategoryName(FOOD));

        service.setBudget(FOOD, UPDATED_LIMIT);

        assertEquals(Optional.of(new BudgetDto(FOOD_ID, UPDATED_LIMIT)), service.findBudgetByCategoryName(FOOD));
    }

    @Test
    void shouldFindBudgetIgnoringCaseAndSurroundingWhitespace() {
        startSession();
        service.setBudget(FOOD, LIMIT);

        assertEquals(Optional.of(new BudgetDto(FOOD_ID, LIMIT)), service.findBudgetByCategoryName(" \t еДА  "));
    }

    @Test
    void shouldReturnEmptyForExpenseCategoryWithoutBudget() {
        Wallet wallet = startSession();
        Category transport = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
        wallet.setBudget(transport.getId(), LIMIT);

        assertTrue(service.findBudgetByCategoryName(FOOD).isEmpty());
    }

    @Test
    void shouldRejectLookingUpBudgetForMissingCategory() {
        startSession();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.findBudgetByCategoryName(TRANSPORT));

        assertEquals("Category not found: " + TRANSPORT, exception.getMessage());
    }

    @Test
    void shouldRejectLookingUpBudgetForIncomeCategory() {
        Wallet wallet = startSession();
        wallet.createCategory(SALARY, TransactionType.INCOME);

        assertThrows(IllegalArgumentException.class, () -> service.findBudgetByCategoryName(SALARY));
    }

    @Test
    void shouldKeepPreviouslyFoundDtoUnchangedAfterBudgetUpdate() {
        startSession();
        service.setBudget(FOOD, LIMIT);
        BudgetDto before = service.findBudgetByCategoryName(FOOD).orElseThrow();

        BudgetDto after = service.setBudget(FOOD, UPDATED_LIMIT);

        assertEquals(new BudgetDto(FOOD_ID, LIMIT), before);
        assertEquals(new BudgetDto(FOOD_ID, UPDATED_LIMIT), after);
    }

    @Test
    void shouldPreserveWalletStateAfterFailedBudgetUpdate() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, LIMIT);
        Transaction expense = wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        assertThrows(IllegalArgumentException.class, () -> service.setBudget(FOOD, BigDecimal.ONE.negate()));

        assertStoredBudget(wallet, LIMIT);
        assertEquals(Optional.of(new BudgetDto(FOOD_ID, LIMIT)), service.findBudgetByCategoryName(FOOD));
        assertEquals(SPENT, wallet.getSpentAmount(FOOD_ID));
        assertEquals(new BigDecimal("3200"), wallet.getRemainingBudget(FOOD_ID));
        assertEquals(List.of(expense), wallet.getTransactions());
    }

    @Test
    void shouldRequireActiveSessionBeforeValidatingArguments() {
        assertThrows(IllegalStateException.class, () -> service.setBudget(null, null));
        assertThrows(IllegalStateException.class, () -> service.findBudgetByCategoryName(null));
    }

    @Test
    void shouldRejectBudgetOperationsAfterSessionEnds() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, LIMIT);
        session.clear();

        assertThrows(IllegalStateException.class, () -> service.setBudget(FOOD, UPDATED_LIMIT));
        assertThrows(IllegalStateException.class, () -> service.findBudgetByCategoryName(FOOD));

        assertStoredBudget(wallet, LIMIT);
    }

    @Test
    void shouldIsolateBudgetsWhenSwitchingUsers() {
        Wallet alicesWallet = startSession();
        User alice = session.requireCurrentUser();
        User bob = User.create("bob", PASSWORD_HASH);
        Wallet bobsWallet = bob.getWallet();
        Category bobsFood = bobsWallet.createCategory(FOOD, TransactionType.EXPENSE);
        BudgetDto alicesBudget = service.setBudget(FOOD, LIMIT);

        session.clear();
        session.start(bob);
        assertTrue(service.findBudgetByCategoryName(FOOD).isEmpty());
        BudgetDto bobsBudget = service.setBudget(FOOD, UPDATED_LIMIT);

        assertEquals(new BudgetDto(bobsFood.getId(), UPDATED_LIMIT), bobsBudget);
        assertEquals(Optional.of(bobsBudget), service.findBudgetByCategoryName(FOOD));
        assertEquals(Set.of(bobsFood.getId()), bobsWallet.getBudgets().keySet());
        session.clear();
        session.start(alice);
        assertEquals(Optional.of(alicesBudget), service.findBudgetByCategoryName(FOOD));
        assertStoredBudget(alicesWallet, LIMIT);
    }

    private Wallet startSession() {
        User user = User.create("alice", PASSWORD_HASH);
        Wallet wallet = user.getWallet();
        wallet.addCategory(new Category(FOOD_ID, FOOD, TransactionType.EXPENSE));
        session.start(user);
        return wallet;
    }

    private static void assertStoredBudget(Wallet wallet, BigDecimal expectedLimit) {
        assertEquals(Set.of(FOOD_ID), wallet.getBudgets().keySet());
        assertEquals(new BudgetDto(FOOD_ID, expectedLimit),
                BudgetDto.fromBudget(wallet.findBudgetByCategoryId(FOOD_ID).orElseThrow()));
    }
}

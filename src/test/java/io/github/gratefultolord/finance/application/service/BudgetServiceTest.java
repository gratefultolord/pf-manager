package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BudgetDto;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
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

    @Test
    void shouldFindBudgetSummaryWithoutExpenses() {
        startSessionWithFoodBudget();

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "0", "4000");
    }

    @Test
    void shouldFindPartiallyUsedBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldFindFullyUsedBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(new BigDecimal("4000.00"), TransactionType.EXPENSE, FOOD_ID);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "4000", "0");
    }

    @Test
    void shouldFindOverBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(new BigDecimal("4500"), TransactionType.EXPENSE, FOOD_ID);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "4500", "-500");
    }

    @Test
    void shouldIncludeExpensesMadeBeforeSettingBudget() {
        Wallet wallet = startSession();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        assertTrue(service.findBudgetSummary(FOOD).isEmpty());

        service.setBudget(FOOD, LIMIT);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldExcludeExpensesOfOtherCategories() {
        Wallet wallet = startSessionWithFoodBudget();
        Category transport = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
        service.setBudget(TRANSPORT, UPDATED_LIMIT);
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("7500"), TransactionType.EXPENSE, transport.getId());

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldCalculateFractionalBudgetAmountsPrecisely() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, new BigDecimal("10.0001"));
        wallet.createTransaction(new BigDecimal("0.1"), TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("0.2"), TransactionType.EXPENSE, FOOD_ID);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "10.0001", "0.3", "9.7001");
    }

    @Test
    void shouldFindBudgetSummaryIgnoringCaseAndSurroundingWhitespace() {
        startSessionWithFoodBudget();

        assertSummary(service.findBudgetSummary(" \t еДА  ").orElseThrow(), FOOD_ID, FOOD, "4000", "0", "4000");
    }

    @Test
    void shouldReturnEmptySummaryForExpenseCategoryWithoutBudget() {
        Wallet wallet = startSession();
        wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
        service.setBudget(TRANSPORT, LIMIT);

        assertTrue(service.findBudgetSummary(FOOD).isEmpty());
    }

    @Test
    void shouldRejectBudgetSummaryForMissingCategory() {
        startSessionWithFoodBudget();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.findBudgetSummary(TRANSPORT));

        assertEquals("Category not found: " + TRANSPORT, exception.getMessage());
    }

    @Test
    void shouldRejectBudgetSummaryForIncomeCategory() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createCategory(SALARY, TransactionType.INCOME);

        assertThrows(IllegalArgumentException.class, () -> service.findBudgetSummary(SALARY));
    }

    @Test
    void shouldRejectInvalidCategoryNamesWhenFindingBudgetSummary() {
        startSession();

        assertThrows(NullPointerException.class, () -> service.findBudgetSummary(null));
        assertThrows(IllegalArgumentException.class, () -> service.findBudgetSummary(""));
        assertThrows(IllegalArgumentException.class, () -> service.findBudgetSummary(" \t "));
    }

    @Test
    void shouldReflectNewTransactionInBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "0", "4000");

        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldReflectUpdatedLimitInBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        service.setBudget(FOOD, UPDATED_LIMIT);

        assertSummary(service.findBudgetSummary(FOOD).orElseThrow(), FOOD_ID, FOOD, "6000", "800", "5200");
    }

    @Test
    void shouldUseCurrentCategoryNameInBudgetSummary() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        wallet.renameCategory(FOOD_ID, "Продукты");

        assertSummary(service.findBudgetSummary("Продукты").orElseThrow(), FOOD_ID, "Продукты", "4000", "800", "3200");
        assertThrows(IllegalArgumentException.class, () -> service.findBudgetSummary(FOOD));
    }

    @Test
    void shouldReturnEmptyListWhenNoBudgetsAreSet() {
        startSession();

        assertEquals(List.of(), service.getBudgetSummaries());
    }

    @Test
    void shouldListOnlyCategoriesWithBudgets() {
        Wallet wallet = startSessionWithFoodBudget();
        Category transport = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
        wallet.createCategory(SALARY, TransactionType.INCOME);
        Category entertainment = wallet.createCategory("Развлечения", TransactionType.EXPENSE);
        service.setBudget(TRANSPORT, UPDATED_LIMIT);
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, entertainment.getId());

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(2, summaries.size());
        assertSummary(summaries.get(0), FOOD_ID, FOOD, "4000", "800", "3200");
        assertSummary(summaries.get(1), transport.getId(), TRANSPORT, "6000", "0", "6000");
    }

    @Test
    void shouldSortBudgetSummariesByCategoryNameIgnoringCase() {
        Wallet wallet = startSession();
        for (String name : List.of("Zulu", "Bravo", "alpha")) {
            wallet.createCategory(name, TransactionType.EXPENSE);
            service.setBudget(name, LIMIT);
        }

        List<String> names = service.getBudgetSummaries().stream().map(BudgetSummary::categoryName).toList();

        assertEquals(List.of("alpha", "Bravo", "Zulu"), names);
    }

    @Test
    void shouldReturnUnmodifiableBudgetSummaryList() {
        startSessionWithFoodBudget();
        List<BudgetSummary> summaries = service.getBudgetSummaries();
        BudgetSummary summary = summaries.getFirst();

        assertThrows(UnsupportedOperationException.class, () -> summaries.add(summary));
        assertThrows(UnsupportedOperationException.class, () -> summaries.remove(summary));

        assertEquals(List.of(summary), summaries);
        assertEquals(List.of(summary), service.getBudgetSummaries());
    }

    @Test
    void shouldKeepBudgetSummarySnapshotsAfterExpensesLimitChangesAndRename() {
        Wallet wallet = startSessionWithFoodBudget();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        BudgetSummary original = service.findBudgetSummary(FOOD).orElseThrow();
        List<BudgetSummary> before = service.getBudgetSummaries();

        wallet.createTransaction(new BigDecimal("200"), TransactionType.EXPENSE, FOOD_ID);
        List<BudgetSummary> afterExpense = service.getBudgetSummaries();
        service.setBudget(FOOD, new BigDecimal("5000"));
        List<BudgetSummary> afterLimitChange = service.getBudgetSummaries();
        wallet.renameCategory(FOOD_ID, "Продукты");
        List<BudgetSummary> afterRename = service.getBudgetSummaries();

        assertSummary(original, FOOD_ID, FOOD, "4000", "800", "3200");
        assertEquals(List.of(original), before);
        assertSummary(afterExpense.getFirst(), FOOD_ID, FOOD, "4000", "1000", "3000");
        assertSummary(afterLimitChange.getFirst(), FOOD_ID, FOOD, "5000", "1000", "4000");
        assertSummary(afterRename.getFirst(), FOOD_ID, "Продукты", "5000", "1000", "4000");
    }

    @Test
    void shouldRejectBudgetSummaryQueriesWithoutSessionAndAfterLogout() {
        assertThrows(IllegalStateException.class, () -> service.findBudgetSummary(null));
        assertThrows(IllegalStateException.class, service::getBudgetSummaries);
        startSessionWithFoodBudget();
        assertEquals(1, service.getBudgetSummaries().size());

        session.clear();

        assertThrows(IllegalStateException.class, () -> service.findBudgetSummary(FOOD));
        assertThrows(IllegalStateException.class, service::getBudgetSummaries);
    }

    @Test
    void shouldIsolateBudgetSummariesWhenSwitchingUsers() {
        Wallet alicesWallet = startSessionWithFoodBudget();
        User alice = session.requireCurrentUser();
        alicesWallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        User bob = User.create("bob", PASSWORD_HASH);
        Category bobsFood = bob.getWallet().createCategory(FOOD, TransactionType.EXPENSE);

        session.clear();
        session.start(bob);
        assertTrue(service.findBudgetSummary(FOOD).isEmpty());
        assertTrue(service.getBudgetSummaries().isEmpty());
        service.setBudget(FOOD, UPDATED_LIMIT);
        bob.getWallet().createTransaction(BigDecimal.TEN, TransactionType.EXPENSE, bobsFood.getId());
        BudgetSummary bobsSummary = service.findBudgetSummary(FOOD).orElseThrow();
        assertSummary(bobsSummary, bobsFood.getId(), FOOD, "6000", "10", "5990");
        assertEquals(List.of(bobsSummary), service.getBudgetSummaries());

        session.clear();
        session.start(alice);
        BudgetSummary alicesSummary = service.findBudgetSummary(FOOD).orElseThrow();
        assertSummary(alicesSummary, FOOD_ID, FOOD, "4000", "800", "3200");
        assertEquals(List.of(alicesSummary), service.getBudgetSummaries());
    }

    @Test
    void shouldCalculateMultipleBudgetSummariesTogether() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID transportId = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE).getId();
        service.setBudget(TRANSPORT, new BigDecimal("2000"));
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("1500"), TransactionType.EXPENSE, transportId);
        wallet.createTransaction(new BigDecimal("1200"), TransactionType.EXPENSE, FOOD_ID);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(2, summaries.size());
        assertSummary(summaries.get(0), FOOD_ID, FOOD, "4000", "2000", "2000");
        assertSummary(summaries.get(1), transportId, TRANSPORT, "2000", "1500", "500");
    }

    @Test
    void shouldShowZeroSpentForUnusedBudgetAlongsideUsedBudget() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID transportId = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE).getId();
        service.setBudget(TRANSPORT, new BigDecimal("2000"));
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(2, summaries.size());
        assertSummary(summaries.get(0), FOOD_ID, FOOD, "4000", "800", "3200");
        assertSummary(summaries.get(1), transportId, TRANSPORT, "2000", "0", "2000");
    }

    @Test
    void shouldExcludeExpensesOfCategoriesWithoutBudgetsFromSummaryList() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID transportId = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE).getId();
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("1500"), TransactionType.EXPENSE, transportId);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(1, summaries.size());
        assertSummary(summaries.getFirst(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldExcludeIncomeFromBudgetSummaries() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID salaryId = wallet.createCategory(SALARY, TransactionType.INCOME).getId();
        wallet.createTransaction(new BigDecimal("60000"), TransactionType.INCOME, salaryId);
        wallet.createTransaction(SPENT, TransactionType.EXPENSE, FOOD_ID);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(1, summaries.size());
        assertSummary(summaries.getFirst(), FOOD_ID, FOOD, "4000", "800", "3200");
    }

    @Test
    void shouldMatchIndividualSummariesWithListedSummaries() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID transportId = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE).getId();
        service.setBudget(TRANSPORT, new BigDecimal("2000.00"));
        wallet.createTransaction(new BigDecimal("800.10"), TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("1500.5"), TransactionType.EXPENSE, transportId);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(2, summaries.size());
        for (BudgetSummary summary : summaries) {
            assertEquals(summary, service.findBudgetSummary(summary.categoryName()).orElseThrow());
        }
    }

    @Test
    void shouldMatchWalletSpentAmountsAndRemainingBudgets() {
        Wallet wallet = startSessionWithFoodBudget();
        UUID transportId = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE).getId();
        service.setBudget(TRANSPORT, new BigDecimal("2000.00"));
        wallet.createTransaction(new BigDecimal("800.10"), TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("2500.5"), TransactionType.EXPENSE, transportId);

        List<BudgetSummary> summaries = service.getBudgetSummaries();

        assertEquals(2, summaries.size());
        for (BudgetSummary summary : summaries) {
            assertEquals(wallet.getSpentAmount(summary.categoryId()), summary.spent());
            assertEquals(wallet.getRemainingBudget(summary.categoryId()), summary.remaining());
        }
    }

    @Test
    void shouldCalculateFractionalOverspendingInSummaryList() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, new BigDecimal("0.30"));
        wallet.createTransaction(new BigDecimal("0.1"), TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("0.2"), TransactionType.EXPENSE, FOOD_ID);
        wallet.createTransaction(new BigDecimal("0.0001"), TransactionType.EXPENSE, FOOD_ID);

        BudgetSummary summary = service.getBudgetSummaries().getFirst();

        assertSummary(summary, FOOD_ID, FOOD, "0.30", "0.3001", "-0.0001");
    }

    @Test
    void shouldPreserveBudgetSummaryScaleForScientificNotation() {
        Wallet wallet = startSession();
        BigDecimal limit = new BigDecimal("4E+3");
        service.setBudget(FOOD, limit);
        wallet.createTransaction(new BigDecimal("1E+3"), TransactionType.EXPENSE, FOOD_ID);

        BudgetSummary expected = new BudgetSummary(FOOD_ID, FOOD, limit,
                new BigDecimal("1000"), new BigDecimal("3000"));

        assertEquals(List.of(expected), service.getBudgetSummaries());
        assertEquals(expected, service.findBudgetSummary(FOOD).orElseThrow());
    }

    private Wallet startSessionWithFoodBudget() {
        Wallet wallet = startSession();
        service.setBudget(FOOD, LIMIT);
        return wallet;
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

    private static void assertSummary(BudgetSummary summary, UUID id, String name, String limit, String spent,
                                      String remaining) {
        assertEquals(id, summary.categoryId());
        assertEquals(name, summary.categoryName());
        assertAmount(limit, summary.limit());
        assertAmount(spent, summary.spent());
        assertAmount(remaining, summary.remaining());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }
}

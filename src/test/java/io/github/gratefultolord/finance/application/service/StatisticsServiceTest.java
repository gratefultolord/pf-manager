package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.CategoryStatistics;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.StatisticsResult;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StatisticsServiceTest {
    private static final String PASSWORD_HASH = "example-hash";
    private static final String FOOD = "Еда";
    private static final String SALARY = "Зарплата";
    private static final String BONUS = "Премия";
    private static final String ENTERTAINMENT = "Развлечения";
    private static final String TRANSPORT = "Транспорт";
    private static final String TRAVEL = "Путешествия";
    private static final String COMMUNICATIONS = "Связь";
    private static final LocalDate NOVEMBER_START = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOVEMBER_END = LocalDate.of(2026, 11, 30);

    private final UserSession session = new UserSession();
    private final StatisticsService statisticsService = new StatisticsService(session);

    @Test
    void shouldRejectNullSession() {
        assertThrows(NullPointerException.class, () -> new StatisticsService(null));
    }

    @Test
    void shouldRejectNullFilterWithActiveSession() {
        startSession();

        assertThrows(NullPointerException.class, () -> statisticsService.getTransactions(null));
    }

    @Test
    void shouldReturnEmptyListForEmptyWallet() {
        startSession();

        assertEquals(List.of(), statisticsService.getTransactions(TransactionFilter.all()));
    }

    @Test
    void shouldKeepInsertionOrderWhenTransactionDatesAreOutOfOrder() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction first = addTransaction(wallet, food, "1200", NOVEMBER_START.plusDays(19).atTime(12, 0));
        Transaction second = addTransaction(wallet, food, "800", NOVEMBER_START.plusDays(4).atTime(12, 0));
        Transaction third = addTransaction(wallet, food, "500", NOVEMBER_START.plusDays(9).atTime(12, 0));

        TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of(FOOD));

        assertEquals(List.of(first, second, third), statisticsService.getTransactions(filter));
    }

    @Test
    void shouldRequireActiveSessionBeforeValidatingFilter() {
        assertThrows(IllegalStateException.class, () -> statisticsService.getTransactions(TransactionFilter.all()));
        assertThrows(IllegalStateException.class, () -> statisticsService.getTransactions(null));
    }

    @Test
    void shouldSummarizeEmptyWalletAsZero() {
        startSession();

        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "0", "0", "0");
    }

    @Test
    void shouldSummarizeEmptyHistoryAndWarnAboutMissingCategories() {
        startSession();
        TransactionFilter filter = categoryFilter(TRAVEL);

        StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(filter);

        assertEquals(new FinanceSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), result.data());
        assertWarnings(result, TRAVEL);
    }

    @Test
    void shouldRetainZeroSeedScaleInFinancialSummary() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        addTransaction(wallet, food, "1E+3", NOVEMBER_START.atStartOfDay());

        FinanceSummary summary = statisticsService.getSummary(TransactionFilter.all());

        assertEquals(new FinanceSummary(BigDecimal.ZERO, new BigDecimal("1000"), new BigDecimal("-1000")), summary);
    }

    @Test
    void shouldRetainFirstAmountScaleInCategoryStatistics() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Transaction expense = addTransaction(wallet, food, "1E+3", NOVEMBER_START.atStartOfDay());

        List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(TransactionFilter.all());

        assertEquals(List.of(expectedStatistics(expense, FOOD, "1E+3")), statistics);
    }

    @Test
    void shouldSummarizeFractionalAmountsWithoutRounding() {
        Wallet wallet = startSession();
        Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        LocalDateTime date = NOVEMBER_START.atStartOfDay();
        addTransaction(wallet, salary, "100.1", date);
        addTransaction(wallet, salary, "0.2", date.plusHours(1));
        addTransaction(wallet, food, "0.0001", date.plusHours(2));
        addTransaction(wallet, food, "3.005", date.plusHours(3));

        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "100.3", "3.0051", "97.2949");
    }

    @Test
    void shouldCalculateZeroBalanceWhenIncomeAndExpensesAreEqual() {
        Wallet wallet = startSession();
        Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        addTransaction(wallet, salary, "100.00", NOVEMBER_START.atStartOfDay());
        addTransaction(wallet, food, "100", NOVEMBER_START.atTime(12, 0));

        assertSummary(statisticsService.getSummary(TransactionFilter.all()), "100", "100", "0");
    }

    @Test
    void shouldValidateSessionBeforeSummaryFilter() {
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummary(TransactionFilter.all()));
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummary(null));

        startSession();

        assertThrows(NullPointerException.class, () -> statisticsService.getSummary(null));
        session.clear();
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummary(TransactionFilter.all()));
    }

    @Test
    void shouldReturnNoCategoryStatisticsForEmptyWallet() {
        startSession();

        assertEquals(List.of(), statisticsService.getCategoryStatistics(TransactionFilter.all()));
    }

    @Test
    void shouldAggregateFractionalAmountsByCategoryWithoutRounding() {
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        Category transport = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
        LocalDateTime date = NOVEMBER_START.atStartOfDay();
        addTransaction(wallet, food, "0.1", date);
        addTransaction(wallet, transport, "1.005", date);
        addTransaction(wallet, food, "0.2", date);
        addTransaction(wallet, transport, "2.005", date);
        addTransaction(wallet, food, "0.0001", date);

        List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(TransactionFilter.all());

        assertEquals(List.of(food.getId(), transport.getId()),
                statistics.stream().map(CategoryStatistics::categoryId).toList());
        assertAmount("0.3001", statistics.get(0).totalAmount());
        assertAmount("3.010", statistics.get(1).totalAmount());
    }

    @Test
    void shouldSortCategoryStatisticsByCurrentNameIgnoringCase() {
        Wallet wallet = startSession();
        LocalDateTime date = NOVEMBER_START.atStartOfDay();
        for (String name : List.of("Zulu", "Bravo", "alpha")) {
            addTransaction(wallet, wallet.createCategory(name, TransactionType.EXPENSE), "1", date);
        }

        List<String> names = statisticsService.getCategoryStatistics(TransactionFilter.all()).stream()
                .map(CategoryStatistics::categoryName)
                .toList();

        assertEquals(List.of("alpha", "Bravo", "Zulu"), names);
    }

    @Test
    void shouldRejectNullCategoryStatisticsFilterWithActiveSession() {
        startSession();

        assertThrows(NullPointerException.class, () -> statisticsService.getCategoryStatistics(null));
    }

    @Test
    void shouldRejectCategoryStatisticsWithoutSessionAndAfterLogout() {
        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatistics(TransactionFilter.all()));
        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatistics(null));
        Wallet wallet = startSession();
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
        addTransaction(wallet, food, "800", NOVEMBER_START.atStartOfDay());
        assertEquals(1, statisticsService.getCategoryStatistics(TransactionFilter.all()).size());

        session.clear();

        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatistics(TransactionFilter.all()));
    }

    @Test
    void shouldRejectNullFilterInAllWarningQueries() {
        startSession();

        assertThrows(NullPointerException.class, () -> statisticsService.getTransactionsWithWarnings(null));
        assertThrows(NullPointerException.class, () -> statisticsService.getSummaryWithWarnings(null));
        assertThrows(NullPointerException.class, () -> statisticsService.getCategoryStatisticsWithWarnings(null));
    }

    @Test
    void shouldRejectWarningQueriesWithoutSessionAndAfterLogout() {
        assertWarningQueriesRequireSession(null);
        startSession();
        assertSummary(statisticsService.getSummaryWithWarnings(TransactionFilter.all()).data(), "0", "0", "0");

        session.clear();

        assertWarningQueriesRequireSession(TransactionFilter.all());
    }

    @Nested
    class WithTransactionHistory {
        private Wallet wallet;
        private Category food;
        private Transaction octoberExpense;
        private Transaction salaryIncome;
        private Transaction earlyFoodExpense;
        private Transaction transportExpense;
        private Transaction bonusIncome;
        private Transaction lateFoodExpense;
        private Transaction entertainmentExpense;
        private Transaction decemberExpense;

        @BeforeEach
        void populateWallet() {
            wallet = startSession();
            food = wallet.createCategory(FOOD, TransactionType.EXPENSE);
            Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);
            Category transport = wallet.createCategory(TRANSPORT, TransactionType.EXPENSE);
            Category bonus = wallet.createCategory(BONUS, TransactionType.INCOME);
            Category entertainment = wallet.createCategory(ENTERTAINMENT, TransactionType.EXPENSE);

            octoberExpense = addTransaction(wallet, food, "500", NOVEMBER_START.minusDays(1).atTime(23, 59));
            salaryIncome = addTransaction(wallet, salary, "60000", NOVEMBER_START.atStartOfDay());
            earlyFoodExpense = addTransaction(wallet, food, "800", NOVEMBER_START.plusDays(4).atTime(12, 0));
            transportExpense = addTransaction(wallet, transport, "1500", NOVEMBER_START.plusDays(9).atTime(12, 0));
            bonusIncome = addTransaction(wallet, bonus, "3000", NOVEMBER_START.plusDays(14).atTime(12, 0));
            lateFoodExpense = addTransaction(wallet, food, "1200", NOVEMBER_START.plusDays(19).atTime(12, 0));
            entertainmentExpense = addTransaction(wallet, entertainment, "3000", NOVEMBER_END.atTime(LocalTime.MAX));
            decemberExpense = addTransaction(wallet, food, "400", NOVEMBER_END.plusDays(1).atStartOfDay());
        }

        @Test
        void shouldReturnAllTransactionsWithoutRestrictions() {
            assertEquals(List.of(octoberExpense, salaryIncome, earlyFoodExpense, transportExpense, bonusIncome,
                    lateFoodExpense, entertainmentExpense, decemberExpense),
                    statisticsService.getTransactions(TransactionFilter.all()));
        }

        @Test
        void shouldFilterByStartDateOnly() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START.plusDays(9), null, null, Set.of());

            assertEquals(List.of(transportExpense, bonusIncome, lateFoodExpense, entertainmentExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterByEndDateOnly() {
            TransactionFilter filter = new TransactionFilter(null, NOVEMBER_START.plusDays(4), null, Set.of());

            assertEquals(List.of(octoberExpense, salaryIncome, earlyFoodExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterByDateRange() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START.plusDays(4), NOVEMBER_START.plusDays(19),
                    null, Set.of());

            assertEquals(List.of(earlyFoodExpense, transportExpense, bonusIncome, lateFoodExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldIncludeTransactionAtStartOfFirstDay() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_START.plusDays(1), null, Set.of());

            assertEquals(List.of(salaryIncome), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldIncludeTransactionAtLastNanosecondOfFinalDay() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_END.minusDays(1), NOVEMBER_END, null, Set.of());

            assertEquals(List.of(entertainmentExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterBySingleCalendarDay() {
            LocalDate day = NOVEMBER_START.plusDays(4);
            Transaction eveningExpense = addTransaction(wallet, food, "40", day.atTime(23, 55));
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of());

            assertEquals(List.of(earlyFoodExpense, eveningExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterIncomeOnly() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.INCOME, Set.of());

            assertEquals(List.of(salaryIncome, bonusIncome), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterExpensesOnly() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of());

            assertEquals(List.of(octoberExpense, earlyFoodExpense, transportExpense, lateFoodExpense,
                    entertainmentExpense, decemberExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterBySingleCategory() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldFilterByAnySelectedCategory() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, TRANSPORT));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, transportExpense, lateFoodExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldResolveCategoryNamesIgnoringCaseAndWhitespace() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(" \t еДА  "));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldAvoidDuplicateTransactionsForDifferentCaseVariants() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of("Еда", "еда", "ЕДА"));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldIncludeKnownCategoriesWhenSomeNamesAreUnknown() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRANSPORT, TRAVEL));

            assertEquals(List.of(transportExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldReturnNoTransactionsWhenAllSelectedCategoriesAreUnknown() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRAVEL, "Связь"));

            assertEquals(List.of(), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldReturnNoTransactionsForExistingCategoryWithNoTransactions() {
            wallet.createCategory(TRAVEL, TransactionType.EXPENSE);
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRAVEL));

            assertEquals(List.of(), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldCombineDateRangeAndType() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE, Set.of());

            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense, entertainmentExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldCombineTypeAndCategories() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of(FOOD, SALARY));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense),
                    statisticsService.getTransactions(filter));
        }

        @Test
        void shouldCombineDateRangeAndCategories() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of(FOOD, SALARY));

            assertEquals(List.of(salaryIncome, earlyFoodExpense, lateFoodExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldApplyAllCriteriaTogether() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                    Set.of(FOOD, TRANSPORT, SALARY));

            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldReturnUnmodifiableResultsWithoutChangingWalletHistory() {
            List<Transaction> history = wallet.getTransactions();
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRANSPORT));
            List<Transaction> results = statisticsService.getTransactions(filter);

            assertThrows(UnsupportedOperationException.class, () -> results.add(octoberExpense));
            assertThrows(UnsupportedOperationException.class, () -> results.remove(transportExpense));

            assertEquals(List.of(transportExpense), results);
            assertEquals(history, wallet.getTransactions());
        }

        @Test
        void shouldKeepPreviousFilterResultsAsSnapshot() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of(FOOD));
            List<Transaction> before = statisticsService.getTransactions(filter);

            Transaction added = addTransaction(wallet, food, "200", NOVEMBER_END.atTime(13, 0));

            assertEquals(List.of(earlyFoodExpense, lateFoodExpense), before);
            assertEquals(List.of(earlyFoodExpense, lateFoodExpense, added), statisticsService.getTransactions(filter));
        }

        @Test
        void shouldResolveCurrentCategoryNameAfterRename() {
            TransactionFilter oldName = new TransactionFilter(null, null, null, Set.of(FOOD));
            List<Transaction> before = statisticsService.getTransactions(oldName);

            wallet.renameCategory(food.getId(), "Продукты");

            assertEquals(List.of(), statisticsService.getTransactions(oldName));
            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense), before);
            TransactionFilter currentName = new TransactionFilter(null, null, null, Set.of("Продукты"));
            assertEquals(before, statisticsService.getTransactions(currentName));
        }

        @Test
        void shouldRejectStatisticsAfterSessionEnds() {
            assertEquals(8, statisticsService.getTransactions(TransactionFilter.all()).size());

            session.clear();

            assertThrows(IllegalStateException.class, () -> statisticsService.getTransactions(TransactionFilter.all()));
        }

        @Test
        void shouldIsolateStatisticsWhenSwitchingUsers() {
            User alice = session.requireCurrentUser();
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE, Set.of(FOOD));
            List<Transaction> alicesResult = statisticsService.getTransactions(filter);

            session.clear();
            User bob = User.create("bob", PASSWORD_HASH);
            session.start(bob);
            assertEquals(List.of(), statisticsService.getTransactions(filter));
            Category bobsFood = bob.getWallet().createCategory(FOOD, TransactionType.EXPENSE);
            Transaction bobsExpense = addTransaction(bob.getWallet(), bobsFood, "2500", NOVEMBER_START.atTime(10, 0));
            assertEquals(List.of(bobsExpense), statisticsService.getTransactions(filter));

            session.clear();
            session.start(alice);

            assertEquals(List.of(earlyFoodExpense, lateFoodExpense), alicesResult);
            assertEquals(alicesResult, statisticsService.getTransactions(filter));
        }

        @Test
        void shouldSummarizeFullTransactionHistory() {
            assertSummary(statisticsService.getSummary(TransactionFilter.all()), "63000", "7400", "55600");
        }

        @Test
        void shouldSummarizeSelectedPeriod() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of());

            assertSummary(statisticsService.getSummary(filter), "63000", "6500", "56500");
        }

        @Test
        void shouldSummarizeWithStartDateOnly() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START.plusDays(9), null, null, Set.of());

            assertSummary(statisticsService.getSummary(filter), "3000", "6100", "-3100");
        }

        @Test
        void shouldSummarizeWithEndDateOnly() {
            TransactionFilter filter = new TransactionFilter(null, NOVEMBER_START.plusDays(4), null, Set.of());

            assertSummary(statisticsService.getSummary(filter), "60000", "1300", "58700");
        }

        @Test
        void shouldSummarizeSingleDay() {
            LocalDate day = NOVEMBER_START.plusDays(4);
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of());

            assertSummary(statisticsService.getSummary(filter), "0", "800", "-800");
        }

        @Test
        void shouldSummarizeOnlyIncome() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.INCOME, Set.of());

            assertSummary(statisticsService.getSummary(filter), "63000", "0", "63000");
        }

        @Test
        void shouldSummarizeOnlyExpenses() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of());

            assertSummary(statisticsService.getSummary(filter), "0", "7400", "-7400");
        }

        @Test
        void shouldSummarizeSingleCategory() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));

            assertSummary(statisticsService.getSummary(filter), "0", "2900", "-2900");
        }

        @Test
        void shouldSummarizeMultipleCategories() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, TRANSPORT));

            assertSummary(statisticsService.getSummary(filter), "0", "4400", "-4400");
        }

        @Test
        void shouldSummarizeUsingAllFilterCriteria() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                    Set.of(FOOD, TRANSPORT, SALARY));

            assertSummary(statisticsService.getSummary(filter), "0", "3500", "-3500");
        }

        @Test
        void shouldSummarizeKnownCategoriesWhenSomeNamesAreUnknown() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRANSPORT, TRAVEL));

            assertSummary(statisticsService.getSummary(filter), "0", "1500", "-1500");
        }

        @Test
        void shouldReturnZeroSummaryWhenAllRequestedCategoriesAreUnknown() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRAVEL, "Связь"));

            assertSummary(statisticsService.getSummary(filter), "0", "0", "0");
        }

        @Test
        void shouldReturnZeroSummaryForPeriodWithoutTransactions() {
            LocalDate day = NOVEMBER_START.plusDays(1);
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of());

            assertSummary(statisticsService.getSummary(filter), "0", "0", "0");
        }

        @Test
        void shouldKeepPreviousSummaryUnchangedAfterNewTransaction() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of());
            FinanceSummary before = statisticsService.getSummary(filter);

            addTransaction(wallet, food, "200", NOVEMBER_END.atTime(13, 0));

            assertSummary(before, "63000", "6500", "56500");
            assertSummary(statisticsService.getSummary(filter), "63000", "6700", "56300");
        }

        @Test
        void shouldMatchFinanceServiceWhenSummarizingAllTransactions() {
            FinanceSummary fullSummary = new FinanceService(session).getSummary();

            FinanceSummary filteredSummary = statisticsService.getSummary(TransactionFilter.all());

            assertEquals(0, fullSummary.totalIncome().compareTo(filteredSummary.totalIncome()));
            assertEquals(0, fullSummary.totalExpenses().compareTo(filteredSummary.totalExpenses()));
            assertEquals(0, fullSummary.balance().compareTo(filteredSummary.balance()));
        }

        @Test
        void shouldIsolateSummariesWhenSwitchingUsers() {
            User alice = session.requireCurrentUser();
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of(FOOD));
            assertSummary(statisticsService.getSummary(filter), "0", "2000", "-2000");

            session.clear();
            User bob = User.create("bob", PASSWORD_HASH);
            session.start(bob);
            assertSummary(statisticsService.getSummary(filter), "0", "0", "0");
            Wallet bobsWallet = bob.getWallet();
            Category bobsFood = bobsWallet.createCategory(FOOD, TransactionType.EXPENSE);
            addTransaction(bobsWallet, bobsFood, "2500", NOVEMBER_START.atTime(10, 0));
            assertSummary(statisticsService.getSummary(filter), "0", "2500", "-2500");

            session.clear();
            session.start(alice);

            assertSummary(statisticsService.getSummary(filter), "0", "2000", "-2000");
        }

        @Test
        void shouldAggregateCategoriesAcrossFullHistory() {
            assertEquals(List.of(
                    expectedStatistics(earlyFoodExpense, FOOD, "2900"),
                    expectedStatistics(salaryIncome, SALARY, "60000"),
                    expectedStatistics(bonusIncome, BONUS, "3000"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")),
                    statisticsService.getCategoryStatistics(TransactionFilter.all()));
        }

        @Test
        void shouldMergeSeveralTransactionsFromSameCategoryIntoOneGroup() {
            LocalDate day = NOVEMBER_START.plusDays(4);
            addTransaction(wallet, food, "200", day.atTime(18, 0));
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of());

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "1000")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateDifferentCategoriesIndependentlyEvenWhenTotalsMatch() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(BONUS, ENTERTAINMENT));

            assertEquals(List.of(expectedStatistics(bonusIncome, BONUS, "3000"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateCategoriesWithinSelectedPeriod() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of());

            assertEquals(List.of(
                    expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(salaryIncome, SALARY, "60000"),
                    expectedStatistics(bonusIncome, BONUS, "3000"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateIncomeCategoriesOnly() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.INCOME, Set.of());

            assertEquals(List.of(expectedStatistics(salaryIncome, SALARY, "60000"),
                    expectedStatistics(bonusIncome, BONUS, "3000")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateExpenseCategoriesOnlyWithPositiveAmounts() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of());

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateSingleSelectedCategory() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateMultipleSelectedCategories() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, TRANSPORT));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldCombineAllCriteriaWhenAggregatingCategories() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                    Set.of(FOOD, TRANSPORT, SALARY));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAggregateKnownCategoriesWhenSomeNamesAreMissing() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRANSPORT, TRAVEL));

            assertEquals(List.of(expectedStatistics(transportExpense, TRANSPORT, "1500")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldReturnNoCategoryStatisticsWhenAllNamesAreMissing() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(TRAVEL, "Связь"));

            assertEquals(List.of(), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldExcludeCategoryWithoutTransactions() {
            wallet.createCategory(TRAVEL, TransactionType.EXPENSE);
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, TRAVEL));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldExcludeCategoryWithoutTransactionsInSelectedPeriod() {
            LocalDate day = NOVEMBER_START.plusDays(4);
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of(FOOD, TRANSPORT));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "800")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldAvoidDoubleCountingForDifferentCaseVariantsOfCategoryName() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD, "еда", "ЕДА"));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldPreserveCategoryIdAndTypeInStatistics() {
            Category salary = wallet.findCategoryByName(SALARY).orElseThrow();
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(SALARY));

            CategoryStatistics statistics = statisticsService.getCategoryStatistics(filter).getFirst();

            assertEquals(salary.getId(), statistics.categoryId());
            assertEquals(salary.getType(), statistics.type());
        }

        @Test
        void shouldUseCategoryNameAfterRename() {
            wallet.renameCategory(food.getId(), "Продукты");
            TransactionFilter currentName = new TransactionFilter(null, null, null, Set.of("Продукты"));
            TransactionFilter oldName = new TransactionFilter(null, null, null, Set.of(FOOD));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, "Продукты", "2900")),
                    statisticsService.getCategoryStatistics(currentName));
            assertEquals(List.of(), statisticsService.getCategoryStatistics(oldName));
        }

        @Test
        void shouldReturnUnmodifiableCategoryStatistics() {
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));
            List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);

            assertThrows(UnsupportedOperationException.class, () -> statistics.add(statistics.getFirst()));
            assertThrows(UnsupportedOperationException.class, () -> statistics.removeFirst());

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900")), statistics);
        }

        @Test
        void shouldKeepPreviousCategoryStatisticsAfterTransactionAndRename() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of());
            List<CategoryStatistics> before = statisticsService.getCategoryStatistics(filter);

            addTransaction(wallet, food, "200", NOVEMBER_END.atTime(13, 0));
            wallet.renameCategory(food.getId(), "Продукты");

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), before);
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, "Продукты", "3100"),
                    expectedStatistics(entertainmentExpense, ENTERTAINMENT, "3000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldMatchFinancialSummaryForFullAndFilteredHistory() {
            TransactionFilter filtered = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                    Set.of(FOOD, TRANSPORT, SALARY));

            assertCategoryTotalsMatchSummary(TransactionFilter.all());
            assertCategoryTotalsMatchSummary(filtered);
        }

        @Test
        void shouldLeaveWalletStateUnchangedWhenAggregatingCategories() {
            wallet.setBudget(food.getId(), new BigDecimal("4000"));
            List<Transaction> history = wallet.getTransactions();
            CategoryService categories = new CategoryService(session);
            BudgetService budgets = new BudgetService(session);
            List<CategoryDto> categorySnapshot = categories.getCategories();
            List<BudgetSummary> budgetSnapshot = budgets.getBudgetSummaries();
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, null, Set.of(FOOD));

            List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000")), statistics);
            assertEquals(history, wallet.getTransactions());
            assertEquals(categorySnapshot, categories.getCategories());
            assertEquals(budgetSnapshot, budgets.getBudgetSummaries());
        }

        @Test
        void shouldIsolateCategoryStatisticsWhenSwitchingUsers() {
            User alice = session.requireCurrentUser();
            TransactionFilter filter = new TransactionFilter(null, null, null, Set.of(FOOD));

            session.clear();
            User bob = User.create("bob", PASSWORD_HASH);
            session.start(bob);
            Wallet bobsWallet = bob.getWallet();
            Category bobsFood = bobsWallet.createCategory(FOOD, TransactionType.EXPENSE);
            Transaction bobsExpense = addTransaction(bobsWallet, bobsFood, "25", NOVEMBER_START.atStartOfDay());
            assertEquals(List.of(expectedStatistics(bobsExpense, FOOD, "25")), statisticsService.getCategoryStatistics(filter));

            session.clear();
            session.start(alice);

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900")),
                    statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldReturnAllTransactionsWithoutWarnings() {
            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(TransactionFilter.all());

            assertEquals(List.of(octoberExpense, salaryIncome, earlyFoodExpense, transportExpense, bonusIncome,
                    lateFoodExpense, entertainmentExpense, decemberExpense), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldReturnTransactionsForExistingCategoriesWithoutWarnings() {
            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter(SALARY, TRANSPORT));

            assertEquals(List.of(salaryIncome, transportExpense), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldReturnPartialTransactionsAndWarnAboutMissingCategory() {
            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter(TRANSPORT, TRAVEL));

            assertEquals(List.of(transportExpense), result.data());
            assertWarnings(result, TRAVEL);
        }

        @Test
        void shouldReturnNoTransactionsAndWarnAboutAllMissingCategories() {
            StatisticsResult<List<Transaction>> result =
                    statisticsService.getTransactionsWithWarnings(categoryFilter(TRAVEL, COMMUNICATIONS));

            assertEquals(List.of(), result.data());
            assertWarnings(result, TRAVEL, COMMUNICATIONS);
        }

        @Test
        void shouldNotWarnAboutExistingCategoryWithoutTransactions() {
            wallet.createCategory(TRAVEL, TransactionType.EXPENSE);

            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter(TRAVEL));

            assertEquals(List.of(), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldNotWarnAboutExistingCategoryExcludedByType() {
            TransactionFilter filter = new TransactionFilter(null, null, TransactionType.EXPENSE, Set.of(SALARY));

            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(filter);

            assertEquals(List.of(), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldPreserveOriginalCaseOfMissingCategoryName() {
            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter("  ПуТешествия  "));

            assertWarnings(result, "ПуТешествия");
        }

        @Test
        void shouldResolveExistingCaseVariantsWithoutDuplicatesOrWarnings() {
            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter("Еда", "еда", "ЕДА"));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldKeepAllCaseVariantsOfMissingCategoryName() {
            StatisticsResult<List<Transaction>> result =
                    statisticsService.getTransactionsWithWarnings(categoryFilter(TRAVEL, "путешествия"));

            assertEquals(List.of(), result.data());
            assertWarnings(result, TRAVEL, "путешествия");
        }

        @Test
        void shouldWarnAboutOldCategoryNameAfterRename() {
            wallet.renameCategory(food.getId(), "Продукты");

            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter(FOOD));

            assertEquals(List.of(), result.data());
            assertWarnings(result, FOOD);
        }

        @Test
        void shouldResolveNewCategoryNameWithoutWarningAfterRename() {
            wallet.renameCategory(food.getId(), "Продукты");

            StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(categoryFilter("Продукты"));

            assertEquals(List.of(octoberExpense, earlyFoodExpense, lateFoodExpense, decemberExpense), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldReturnSummaryWithoutWarnings() {
            StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(TransactionFilter.all());

            assertSummary(result.data(), "63000", "7400", "55600");
            assertWarnings(result);
        }

        @Test
        void shouldSummarizeExistingCategoriesAndWarnAboutMissingOnes() {
            StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(categoryFilter(FOOD, TRANSPORT, TRAVEL));

            assertSummary(result.data(), "0", "4400", "-4400");
            assertWarnings(result, TRAVEL);
        }

        @Test
        void shouldReturnZeroSummaryAndWarningsWhenAllCategoriesAreMissing() {
            StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(categoryFilter(TRAVEL, COMMUNICATIONS));

            assertSummary(result.data(), "0", "0", "0");
            assertWarnings(result, TRAVEL, COMMUNICATIONS);
        }

        @Test
        void shouldApplyAllCriteriaAndReturnWarningsInSummary() {
            StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(combinedFilterWithMissingCategory());

            assertSummary(result.data(), "0", "3500", "-3500");
            assertWarnings(result, TRAVEL);
        }

        @Test
        void shouldReturnCategoryStatisticsWithoutWarnings() {
            StatisticsResult<List<CategoryStatistics>> result =
                    statisticsService.getCategoryStatisticsWithWarnings(categoryFilter(SALARY, FOOD));

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2900"),
                    expectedStatistics(salaryIncome, SALARY, "60000")), result.data());
            assertWarnings(result);
        }

        @Test
        void shouldAggregateExistingCategoriesAndWarnAboutMissingOnes() {
            StatisticsResult<List<CategoryStatistics>> result =
                    statisticsService.getCategoryStatisticsWithWarnings(categoryFilter(TRANSPORT, TRAVEL));

            assertEquals(List.of(expectedStatistics(transportExpense, TRANSPORT, "1500")), result.data());
            assertWarnings(result, TRAVEL);
        }

        @Test
        void shouldReturnNoCategoryStatisticsAndWarnWhenAllCategoriesAreMissing() {
            StatisticsResult<List<CategoryStatistics>> result =
                    statisticsService.getCategoryStatisticsWithWarnings(categoryFilter(TRAVEL, COMMUNICATIONS));

            assertEquals(List.of(), result.data());
            assertWarnings(result, TRAVEL, COMMUNICATIONS);
        }

        @Test
        void shouldApplyAllCriteriaAndReturnWarningsInCategoryStatistics() {
            StatisticsResult<List<CategoryStatistics>> result =
                    statisticsService.getCategoryStatisticsWithWarnings(combinedFilterWithMissingCategory());

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), result.data());
            assertWarnings(result, TRAVEL);
        }

        @Test
        void shouldNotWarnAboutNoTransactionsInSelectedPeriod() {
            LocalDate day = NOVEMBER_START.plusDays(1);
            TransactionFilter filter = new TransactionFilter(day, day, null, Set.of(FOOD));

            StatisticsResult<List<Transaction>> transactions = statisticsService.getTransactionsWithWarnings(filter);
            StatisticsResult<FinanceSummary> summary = statisticsService.getSummaryWithWarnings(filter);
            StatisticsResult<List<CategoryStatistics>> statistics = statisticsService.getCategoryStatisticsWithWarnings(filter);

            assertEquals(List.of(), transactions.data());
            assertSummary(summary.data(), "0", "0", "0");
            assertEquals(List.of(), statistics.data());
            assertWarnings(transactions);
            assertWarnings(summary);
            assertWarnings(statistics);
        }

        @Test
        void shouldReturnSameWarningsForAllQueryTypes() {
            TransactionFilter filter = new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                    Set.of(FOOD, SALARY, TRAVEL, COMMUNICATIONS));

            assertWarnings(statisticsService.getTransactionsWithWarnings(filter), TRAVEL, COMMUNICATIONS);
            assertWarnings(statisticsService.getSummaryWithWarnings(filter), TRAVEL, COMMUNICATIONS);
            assertWarnings(statisticsService.getCategoryStatisticsWithWarnings(filter), TRAVEL, COMMUNICATIONS);
        }

        @Test
        void shouldMatchTransactionDataBetweenOldAndNewApis() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            assertEquals(statisticsService.getTransactions(filter), statisticsService.getTransactionsWithWarnings(filter).data());
        }

        @Test
        void shouldMatchSummaryDataBetweenOldAndNewApis() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            assertEquals(statisticsService.getSummary(filter), statisticsService.getSummaryWithWarnings(filter).data());
        }

        @Test
        void shouldMatchCategoryStatisticsDataBetweenOldAndNewApis() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            assertEquals(statisticsService.getCategoryStatistics(filter),
                    statisticsService.getCategoryStatisticsWithWarnings(filter).data());
        }

        @Test
        void shouldReturnUnmodifiableDataListsInWarningQueries() {
            TransactionFilter filter = categoryFilter(TRANSPORT, TRAVEL);
            List<Transaction> transactions = statisticsService.getTransactionsWithWarnings(filter).data();
            List<CategoryStatistics> statistics = statisticsService.getCategoryStatisticsWithWarnings(filter).data();
            CategoryStatistics transport = expectedStatistics(transportExpense, TRANSPORT, "1500");

            assertThrows(UnsupportedOperationException.class, () -> transactions.add(octoberExpense));
            assertThrows(UnsupportedOperationException.class, transactions::removeFirst);
            assertThrows(UnsupportedOperationException.class, () -> statistics.add(transport));
            assertThrows(UnsupportedOperationException.class, statistics::removeFirst);

            assertEquals(List.of(transportExpense), transactions);
            assertEquals(List.of(transport), statistics);
        }

        @Test
        void shouldReturnUnmodifiableWarningNamesFromAllQueryTypes() {
            TransactionFilter filter = categoryFilter(FOOD, TRAVEL);
            List<StatisticsResult<?>> results = List.of(statisticsService.getTransactionsWithWarnings(filter),
                    statisticsService.getSummaryWithWarnings(filter), statisticsService.getCategoryStatisticsWithWarnings(filter));

            for (StatisticsResult<?> result : results) {
                assertThrows(UnsupportedOperationException.class, () -> result.missingCategoryNames().add(COMMUNICATIONS));
                assertThrows(UnsupportedOperationException.class, () -> result.missingCategoryNames().remove(TRAVEL));
                assertWarnings(result, TRAVEL);
            }
        }

        @Test
        void shouldKeepPreviousDataAndWarningsAfterCategoryAndTransactionAreAdded() {
            TransactionFilter filter = categoryFilter(TRANSPORT, TRAVEL);
            StatisticsResult<List<Transaction>> before = statisticsService.getTransactionsWithWarnings(filter);
            StatisticsResult<FinanceSummary> summaryBefore = statisticsService.getSummaryWithWarnings(filter);
            StatisticsResult<List<CategoryStatistics>> statisticsBefore = statisticsService.getCategoryStatisticsWithWarnings(filter);

            Category travel = wallet.createCategory(TRAVEL, TransactionType.EXPENSE);
            Transaction travelExpense = addTransaction(wallet, travel, "200", NOVEMBER_END.atTime(12, 0));

            StatisticsResult<List<Transaction>> after = statisticsService.getTransactionsWithWarnings(filter);
            assertEquals(List.of(transportExpense), before.data());
            assertWarnings(before, TRAVEL);
            assertSummary(summaryBefore.data(), "0", "1500", "-1500");
            assertWarnings(summaryBefore, TRAVEL);
            assertEquals(List.of(expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsBefore.data());
            assertWarnings(statisticsBefore, TRAVEL);
            assertEquals(List.of(transportExpense, travelExpense), after.data());
            assertWarnings(after);
        }

        @Test
        void shouldSummarizeSameFilterOnRepeatedCalls() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            FinanceSummary first = statisticsService.getSummary(filter);
            FinanceSummary second = statisticsService.getSummary(filter);

            assertSummary(first, "0", "3500", "-3500");
            assertEquals(first, second);
        }

        @Test
        void shouldAggregateCategoriesForSameFilterOnRepeatedCalls() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            List<CategoryStatistics> first = statisticsService.getCategoryStatistics(filter);
            List<CategoryStatistics> second = statisticsService.getCategoryStatistics(filter);

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), first);
            assertEquals(first, second);
        }

        @Test
        void shouldQueryHistoryThenSummaryThenCategoryStatisticsWithSameFilter() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            List<Transaction> history = statisticsService.getTransactions(filter);
            FinanceSummary summary = statisticsService.getSummary(filter);
            List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);

            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense), history);
            assertSummary(summary, "0", "3500", "-3500");
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statistics);
        }

        @Test
        void shouldQueryCategoryStatisticsThenSummaryThenHistoryWithSameFilter() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);
            FinanceSummary summary = statisticsService.getSummary(filter);
            List<Transaction> history = statisticsService.getTransactions(filter);

            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statistics);
            assertSummary(summary, "0", "3500", "-3500");
            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense), history);
        }

        @Test
        void shouldMatchTotalsCalculatedFromMaterializedHistory() {
            TransactionFilter filter = combinedFilterWithMissingCategory();
            List<Transaction> history = statisticsService.getTransactions(filter);
            BigDecimal income = history.stream()
                    .filter(transaction -> transaction.getType() == TransactionType.INCOME)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal expenses = history.stream()
                    .filter(transaction -> transaction.getType() == TransactionType.EXPENSE)
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            FinanceSummary summary = statisticsService.getSummary(filter);
            List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);

            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense), history);
            assertEquals(new FinanceSummary(income, expenses, income.subtract(expenses)), summary);
            assertEquals(income, sumCategoryAmounts(statistics, TransactionType.INCOME));
            assertEquals(expenses, sumCategoryAmounts(statistics, TransactionType.EXPENSE));
        }

        @Test
        void shouldReturnEmptyStatisticsOnRepeatedQueriesForOnlyMissingCategories() {
            TransactionFilter filter = categoryFilter(TRAVEL, COMMUNICATIONS);

            assertEquals(List.of(), statisticsService.getCategoryStatistics(filter));
            StatisticsResult<List<CategoryStatistics>> result = statisticsService.getCategoryStatisticsWithWarnings(filter);
            assertEquals(List.of(), result.data());
            assertWarnings(result, TRAVEL, COMMUNICATIONS);
        }

        @Test
        void shouldKeepWarningsWhenAlternatingCombinedQueries() {
            TransactionFilter filter = combinedFilterWithMissingCategory();

            StatisticsResult<FinanceSummary> summary = statisticsService.getSummaryWithWarnings(filter);
            StatisticsResult<List<Transaction>> history = statisticsService.getTransactionsWithWarnings(filter);
            StatisticsResult<List<CategoryStatistics>> statistics = statisticsService.getCategoryStatisticsWithWarnings(filter);

            assertWarnings(summary, TRAVEL);
            assertWarnings(history, TRAVEL);
            assertWarnings(statistics, TRAVEL);
            assertSummary(summary.data(), "0", "3500", "-3500");
            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense), history.data());
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statistics.data());
        }

        @Test
        void shouldIncludeNewMatchingTransactionWhenReusingFilter() {
            TransactionFilter filter = combinedFilterWithMissingCategory();
            assertSummary(statisticsService.getSummary(filter), "0", "3500", "-3500");
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));

            Category food = wallet.findCategoryById(earlyFoodExpense.getCategoryId()).orElseThrow();
            Transaction added = addTransaction(wallet, food, "200", NOVEMBER_END.atStartOfDay());

            assertEquals(List.of(earlyFoodExpense, transportExpense, lateFoodExpense, added),
                    statisticsService.getTransactions(filter));
            assertSummary(statisticsService.getSummary(filter), "0", "3700", "-3700");
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2200"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsService.getCategoryStatistics(filter));
        }

        @Test
        void shouldKeepPriorAggregatesAndWarningsAfterNewQueries() {
            TransactionFilter filter = combinedFilterWithMissingCategory();
            StatisticsResult<FinanceSummary> summaryBefore = statisticsService.getSummaryWithWarnings(filter);
            StatisticsResult<List<CategoryStatistics>> statisticsBefore = statisticsService.getCategoryStatisticsWithWarnings(filter);

            Category travel = wallet.createCategory(TRAVEL, TransactionType.EXPENSE);
            Transaction added = addTransaction(wallet, travel, "200", NOVEMBER_END.atStartOfDay());
            StatisticsResult<FinanceSummary> summaryAfter = statisticsService.getSummaryWithWarnings(filter);
            StatisticsResult<List<CategoryStatistics>> statisticsAfter = statisticsService.getCategoryStatisticsWithWarnings(filter);

            assertSummary(summaryAfter.data(), "0", "3700", "-3700");
            assertWarnings(summaryAfter);
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(added, TRAVEL, "200"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsAfter.data());
            assertWarnings(statisticsAfter);
            assertSummary(summaryBefore.data(), "0", "3500", "-3500");
            assertWarnings(summaryBefore, TRAVEL);
            assertEquals(List.of(expectedStatistics(earlyFoodExpense, FOOD, "2000"),
                    expectedStatistics(transportExpense, TRANSPORT, "1500")), statisticsBefore.data());
            assertWarnings(statisticsBefore, TRAVEL);
        }

        @Test
        void shouldResolveDataAndWarningsForCurrentUserAfterAccountSwitch() {
            User alice = session.requireCurrentUser();
            TransactionFilter filter = categoryFilter(FOOD, TRAVEL, TRANSPORT);
            StatisticsResult<List<Transaction>> alicesResult = statisticsService.getTransactionsWithWarnings(filter);
            assertEquals(List.of(octoberExpense, earlyFoodExpense, transportExpense, lateFoodExpense, decemberExpense),
                    alicesResult.data());
            assertWarnings(alicesResult, TRAVEL);

            session.clear();
            User bob = User.create("bob", PASSWORD_HASH);
            session.start(bob);
            Wallet bobsWallet = bob.getWallet();
            Category bobsFood = bobsWallet.createCategory(FOOD, TransactionType.EXPENSE);
            Category bobsTravel = bobsWallet.createCategory(TRAVEL, TransactionType.EXPENSE);
            Transaction bobsMeal = addTransaction(bobsWallet, bobsFood, "250", NOVEMBER_START.atStartOfDay());
            Transaction bobsTrip = addTransaction(bobsWallet, bobsTravel, "300", NOVEMBER_END.atStartOfDay());
            StatisticsResult<List<Transaction>> bobsResult = statisticsService.getTransactionsWithWarnings(filter);
            assertEquals(List.of(bobsMeal, bobsTrip), bobsResult.data());
            assertWarnings(bobsResult, TRANSPORT);

            session.clear();
            session.start(alice);

            assertEquals(alicesResult, statisticsService.getTransactionsWithWarnings(filter));
            assertWarnings(alicesResult, TRAVEL);
        }
    }

    private void assertWarningQueriesRequireSession(TransactionFilter filter) {
        assertThrows(IllegalStateException.class, () -> statisticsService.getTransactionsWithWarnings(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getSummaryWithWarnings(filter));
        assertThrows(IllegalStateException.class, () -> statisticsService.getCategoryStatisticsWithWarnings(filter));
    }

    private static TransactionFilter categoryFilter(String... categoryNames) {
        return new TransactionFilter(null, null, null, Set.of(categoryNames));
    }

    private static TransactionFilter combinedFilterWithMissingCategory() {
        return new TransactionFilter(NOVEMBER_START, NOVEMBER_END, TransactionType.EXPENSE,
                Set.of(FOOD, TRANSPORT, SALARY, TRAVEL));
    }

    private static void assertWarnings(StatisticsResult<?> result, String... missingNames) {
        assertEquals(Set.of(missingNames), result.missingCategoryNames());
        assertEquals(missingNames.length > 0, result.hasMissingCategories());
    }

    private void assertCategoryTotalsMatchSummary(TransactionFilter filter) {
        List<CategoryStatistics> statistics = statisticsService.getCategoryStatistics(filter);
        FinanceSummary summary = statisticsService.getSummary(filter);

        assertEquals(0, summary.totalIncome().compareTo(sumCategoryAmounts(statistics, TransactionType.INCOME)));
        assertEquals(0, summary.totalExpenses().compareTo(sumCategoryAmounts(statistics, TransactionType.EXPENSE)));
    }

    private static BigDecimal sumCategoryAmounts(List<CategoryStatistics> statistics, TransactionType type) {
        return statistics.stream()
                .filter(category -> category.type() == type)
                .map(CategoryStatistics::totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static CategoryStatistics expectedStatistics(Transaction transaction, String name, String amount) {
        return new CategoryStatistics(transaction.getCategoryId(), name, transaction.getType(), new BigDecimal(amount));
    }

    private Wallet startSession() {
        User user = User.create("alice", PASSWORD_HASH);
        session.start(user);
        return user.getWallet();
    }

    private static Transaction addTransaction(Wallet wallet, Category category, String amount, LocalDateTime createdAt) {
        Transaction transaction = new Transaction(UUID.randomUUID(), new BigDecimal(amount), category.getType(),
                category.getId(), createdAt);
        wallet.addTransaction(transaction);
        return transaction;
    }

    private static void assertSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }
}

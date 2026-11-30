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

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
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
    private static final String TRANSPORT = "Транспорт";
    private static final String TRAVEL = "Путешествия";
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
            Category bonus = wallet.createCategory("Премия", TransactionType.INCOME);
            Category entertainment = wallet.createCategory("Развлечения", TransactionType.EXPENSE);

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

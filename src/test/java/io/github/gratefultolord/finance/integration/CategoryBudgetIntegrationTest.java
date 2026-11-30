package io.github.gratefultolord.finance.integration;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.BudgetDto;
import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.service.AuthService;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.repository.UserRepository;
import io.github.gratefultolord.finance.core.security.PasswordHasher;
import io.github.gratefultolord.finance.infrastructure.repository.InMemoryUserRepository;
import io.github.gratefultolord.finance.infrastructure.security.Pbkdf2PasswordHasher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryBudgetIntegrationTest {
    private static final String SALARY = "Зарплата";
    private static final String BONUS = "Премия";
    private static final String FOOD = "Еда";
    private static final String GROCERIES = "Продукты";
    private static final String ENTERTAINMENT = "Развлечения";
    private static final String UTILITIES = "Коммунальные услуги";
    private static final String TRANSPORT = "Транспорт";

    private final UserRepository userRepository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
    private final AuthService authService = new AuthService(userRepository, passwordHasher);
    private final UserSession session = new UserSession();
    private final FinanceService financeService = new FinanceService(session);
    private final CategoryService categoryService = new CategoryService(session);
    private final BudgetService budgetService = new BudgetService(session);
    private final char[] password = "example-password".toCharArray();

    @AfterEach
    void clearPassword() {
        Arrays.fill(password, '\0');
    }

    @Test
    void shouldCompleteCategoryAndBudgetWorkflow() {
        registerAndLogin("alice");
        CategoryDto salary = categoryService.createCategory(SALARY, TransactionType.INCOME);
        CategoryDto bonus = categoryService.createCategory(BONUS, TransactionType.INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        CategoryDto entertainment = categoryService.createCategory(ENTERTAINMENT, TransactionType.EXPENSE);
        CategoryDto utilities = categoryService.createCategory(UTILITIES, TransactionType.EXPENSE);
        CategoryDto transport = categoryService.createCategory(TRANSPORT, TransactionType.EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        budgetService.setBudget(ENTERTAINMENT, new BigDecimal("3000"));
        budgetService.setBudget(UTILITIES, new BigDecimal("2500"));

        Transaction salaryIncome = financeService.addIncome(new BigDecimal("60000"), SALARY);
        Transaction bonusIncome = financeService.addIncome(new BigDecimal("3000"), BONUS);
        Transaction foodExpense = financeService.addExpense(new BigDecimal("800"), FOOD);
        Transaction entertainmentExpense = financeService.addExpense(new BigDecimal("3000"), ENTERTAINMENT);
        Transaction utilitiesExpense = financeService.addExpense(new BigDecimal("3000"), UTILITIES);
        Transaction transportExpense = financeService.addExpense(new BigDecimal("1500"), TRANSPORT);

        assertFinanceSummary(financeService.getSummary(), "63000", "8300", "54700");
        assertEquals(List.of(salaryIncome, bonusIncome, foodExpense, entertainmentExpense, utilitiesExpense,
                transportExpense), financeService.getTransactions());
        assertTransaction(salaryIncome, salary, "60000");
        assertTransaction(bonusIncome, bonus, "3000");
        assertTransaction(foodExpense, food, "800");
        assertTransaction(entertainmentExpense, entertainment, "3000");
        assertTransaction(utilitiesExpense, utilities, "3000");
        assertTransaction(transportExpense, transport, "1500");
        assertEquals(List.of(food, salary, utilities, bonus, entertainment, transport), categoryService.getCategories());

        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        assertEquals(3, budgets.size());
        assertBudgetSummary(budgets.get(0), food, "4000", "800", "3200");
        assertBudgetSummary(budgets.get(1), utilities, "2500", "3000", "-500");
        assertBudgetSummary(budgets.get(2), entertainment, "3000", "3000", "0");
        assertTrue(budgetService.findBudgetByCategoryName(TRANSPORT).isEmpty());
        assertTrue(budgetService.findBudgetSummary(TRANSPORT).isEmpty());
    }

    @Test
    void shouldPreserveFinancialLinksAfterCategoryRename() {
        registerAndLogin("alice");
        CategoryDto food = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        BudgetDto originalBudget = budgetService.setBudget(FOOD, new BigDecimal("4000"));
        Transaction originalExpense = financeService.addExpense(new BigDecimal("800"), FOOD);

        CategoryDto renamed = categoryService.renameCategory(FOOD, GROCERIES);

        assertEquals(new CategoryDto(food.id(), GROCERIES, TransactionType.EXPENSE), renamed);
        assertEquals(List.of(renamed), categoryService.getCategories());
        assertTrue(categoryService.findCategoryByName(FOOD).isEmpty());
        assertEquals(List.of(originalExpense), financeService.getTransactions());
        assertTransaction(originalExpense, renamed, "800");
        assertEquals(originalBudget, budgetService.findBudgetByCategoryName(GROCERIES).orElseThrow());
        assertBudgetSummary(budgetService.findBudgetSummary(GROCERIES).orElseThrow(), renamed, "4000", "800", "3200");
        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(BigDecimal.ONE, FOOD));
        assertThrows(IllegalArgumentException.class, () -> budgetService.findBudgetByCategoryName(FOOD));
        assertThrows(IllegalArgumentException.class, () -> budgetService.findBudgetSummary(FOOD));

        Transaction newExpense = financeService.addExpense(new BigDecimal("200"), GROCERIES);

        assertTransaction(newExpense, renamed, "200");
        assertEquals(List.of(originalExpense, newExpense), financeService.getTransactions());
        assertBudgetSummary(budgetService.findBudgetSummary(GROCERIES).orElseThrow(), renamed, "4000", "1000", "3000");
    }

    @Test
    void shouldUpdateBudgetWithoutChangingFinancialHistory() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, TransactionType.INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        financeService.addExpense(new BigDecimal("800"), FOOD);
        FinanceSummary financialSummary = financeService.getSummary();
        List<Transaction> history = financeService.getTransactions();
        assertFinanceSummary(financialSummary, "5000", "800", "4200");
        assertBudgetSummary(budgetService.findBudgetSummary(FOOD).orElseThrow(), food, "4000", "800", "3200");

        budgetService.setBudget(FOOD, new BigDecimal("500"));

        assertBudgetSummary(budgetService.findBudgetSummary(FOOD).orElseThrow(), food, "500", "800", "-300");
        assertEquals(financialSummary, financeService.getSummary());
        assertEquals(history, financeService.getTransactions());

        budgetService.setBudget(FOOD, new BigDecimal("5000"));

        BudgetSummary updated = budgetService.findBudgetSummary(FOOD).orElseThrow();
        assertBudgetSummary(updated, food, "5000", "800", "4200");
        assertEquals(List.of(updated), budgetService.getBudgetSummaries());
        assertEquals(financialSummary, financeService.getSummary());
        assertEquals(history, financeService.getTransactions());
    }

    @Test
    void shouldRetainCategoriesAndBudgetsAfterRelogin() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, TransactionType.INCOME);
        CategoryDto food = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        BudgetDto budget = budgetService.setBudget(FOOD, new BigDecimal("4000"));
        Transaction income = financeService.addIncome(new BigDecimal("5000"), SALARY);
        Transaction expense = financeService.addExpense(new BigDecimal("800"), FOOD);
        List<CategoryDto> categories = categoryService.getCategories();
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        FinanceSummary financialSummary = financeService.getSummary();
        List<Transaction> history = financeService.getTransactions();

        session.clear();
        login("alice");

        assertState(categories, budgets, financialSummary, history);
        assertEquals(budget, budgetService.findBudgetByCategoryName(FOOD).orElseThrow());
        Transaction newExpense = financeService.addExpense(new BigDecimal("200"), FOOD);
        assertEquals(List.of(income, expense, newExpense), financeService.getTransactions());
        assertBudgetSummary(budgetService.findBudgetSummary(FOOD).orElseThrow(), food, "4000", "1000", "3000");
        assertFinanceSummary(financeService.getSummary(), "5000", "1000", "4000");
    }

    @Test
    void shouldIsolateCategoriesAndBudgetsBetweenAccounts() {
        registerAndLogin("alice");
        CategoryDto alicesFood = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        BudgetDto alicesBudget = budgetService.setBudget(FOOD, new BigDecimal("4000"));
        Transaction alicesExpense = financeService.addExpense(new BigDecimal("800"), FOOD);
        BudgetSummary alicesBudgetSummary = budgetService.findBudgetSummary(FOOD).orElseThrow();
        assertBudgetSummary(alicesBudgetSummary, alicesFood, "4000", "800", "3200");

        session.clear();
        registerAndLogin("bob");
        assertTrue(categoryService.getCategories().isEmpty());
        assertTrue(budgetService.getBudgetSummaries().isEmpty());
        assertTrue(financeService.getTransactions().isEmpty());
        CategoryDto bobsFood = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("6000"));
        Transaction bobsExpense = financeService.addExpense(new BigDecimal("3000"), FOOD);
        assertNotEquals(alicesFood.id(), bobsFood.id());
        assertBudgetSummary(budgetService.findBudgetSummary(FOOD).orElseThrow(), bobsFood, "6000", "3000", "3000");

        CategoryDto renamed = categoryService.renameCategory(FOOD, GROCERIES);
        budgetService.setBudget(GROCERIES, new BigDecimal("7000"));
        assertEquals(List.of(renamed), categoryService.getCategories());
        assertBudgetSummary(budgetService.findBudgetSummary(GROCERIES).orElseThrow(), renamed, "7000", "3000", "4000");
        assertEquals(List.of(bobsExpense), financeService.getTransactions());
        session.clear();
        login("alice");

        assertEquals(List.of(alicesFood), categoryService.getCategories());
        assertTrue(categoryService.findCategoryByName(GROCERIES).isEmpty());
        assertEquals(alicesBudget, budgetService.findBudgetByCategoryName(FOOD).orElseThrow());
        assertEquals(List.of(alicesBudgetSummary), budgetService.getBudgetSummaries());
        assertEquals(List.of(alicesExpense), financeService.getTransactions());
        assertFinanceSummary(financeService.getSummary(), "0", "800", "-800");
    }

    @Test
    void shouldPreserveStateAfterRejectedCategoryAndBudgetOperations() {
        registerAndLogin("alice");
        categoryService.createCategory(SALARY, TransactionType.INCOME);
        categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        budgetService.setBudget(FOOD, new BigDecimal("4000"));
        financeService.addIncome(new BigDecimal("5000"), SALARY);
        financeService.addExpense(new BigDecimal("800"), FOOD);
        List<CategoryDto> categories = categoryService.getCategories();
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        FinanceSummary summary = financeService.getSummary();
        List<Transaction> history = financeService.getTransactions();

        assertThrows(IllegalArgumentException.class, () -> categoryService.createCategory("ЕДА", TransactionType.EXPENSE));
        assertState(categories, budgets, summary, history);
        assertThrows(IllegalArgumentException.class, () -> categoryService.renameCategory(FOOD, SALARY));
        assertState(categories, budgets, summary, history);
        assertThrows(IllegalArgumentException.class, () -> budgetService.setBudget(SALARY, BigDecimal.ONE));
        assertState(categories, budgets, summary, history);
        assertThrows(IllegalArgumentException.class, () -> budgetService.setBudget(FOOD, BigDecimal.ONE.negate()));
        assertState(categories, budgets, summary, history);
        assertThrows(IllegalArgumentException.class, () -> financeService.addExpense(BigDecimal.ONE, TRANSPORT));
        assertState(categories, budgets, summary, history);
    }

    @Test
    void shouldRejectCategoryAndBudgetOperationsOutsideSession() {
        authService.register("alice", password);
        assertCategoryAndBudgetOperationsRequireSession();

        login("alice");
        CategoryDto food = categoryService.createCategory(FOOD, TransactionType.EXPENSE);
        assertEquals(food, categoryService.findCategoryByName(FOOD).orElseThrow());
        assertEquals(List.of(food), categoryService.getCategories());
        BudgetDto budget = budgetService.setBudget(FOOD, new BigDecimal("4000"));
        financeService.addExpense(new BigDecimal("800"), FOOD);
        CategoryDto renamed = categoryService.renameCategory(FOOD, GROCERIES);
        assertEquals(budget, budgetService.findBudgetByCategoryName(GROCERIES).orElseThrow());
        BudgetSummary summary = budgetService.findBudgetSummary(GROCERIES).orElseThrow();
        assertBudgetSummary(summary, renamed, "4000", "800", "3200");
        assertEquals(List.of(summary), budgetService.getBudgetSummaries());

        session.clear();
        assertCategoryAndBudgetOperationsRequireSession();
    }

    private void registerAndLogin(String username) {
        authService.register(username, password);
        login(username);
    }

    private void login(String username) {
        session.start(authService.login(username, password));
    }

    private void assertState(List<CategoryDto> categories, List<BudgetSummary> budgets,
                             FinanceSummary financialSummary, List<Transaction> history) {
        assertEquals(categories, categoryService.getCategories());
        assertEquals(budgets, budgetService.getBudgetSummaries());
        assertEquals(financialSummary, financeService.getSummary());
        assertEquals(history, financeService.getTransactions());
    }

    private void assertCategoryAndBudgetOperationsRequireSession() {
        assertThrows(IllegalStateException.class, () -> categoryService.createCategory(FOOD, TransactionType.EXPENSE));
        assertThrows(IllegalStateException.class, categoryService::getCategories);
        assertThrows(IllegalStateException.class, () -> categoryService.findCategoryByName(FOOD));
        assertThrows(IllegalStateException.class, () -> categoryService.renameCategory(FOOD, GROCERIES));
        assertThrows(IllegalStateException.class, () -> budgetService.setBudget(FOOD, BigDecimal.TEN));
        assertThrows(IllegalStateException.class, () -> budgetService.findBudgetByCategoryName(FOOD));
        assertThrows(IllegalStateException.class, () -> budgetService.findBudgetSummary(FOOD));
        assertThrows(IllegalStateException.class, budgetService::getBudgetSummaries);
    }

    private static void assertTransaction(Transaction transaction, CategoryDto category, String amount) {
        assertEquals(category.id(), transaction.getCategoryId());
        assertEquals(category.type(), transaction.getType());
        assertAmount(amount, transaction.getAmount());
    }

    private static void assertFinanceSummary(FinanceSummary summary, String income, String expenses, String balance) {
        assertAmount(income, summary.totalIncome());
        assertAmount(expenses, summary.totalExpenses());
        assertAmount(balance, summary.balance());
    }

    private static void assertBudgetSummary(BudgetSummary summary, CategoryDto category, String limit, String spent,
                                            String remaining) {
        assertEquals(category.id(), summary.categoryId());
        assertEquals(category.name(), summary.categoryName());
        assertAmount(limit, summary.limit());
        assertAmount(spent, summary.spent());
        assertAmount(remaining, summary.remaining());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected amount " + expected + " but was " + actual);
    }
}

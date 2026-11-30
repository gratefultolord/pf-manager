package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryServiceTest {
    private static final String PASSWORD_HASH = "example-hash";
    private static final String SALARY = "Зарплата";
    private static final String FOOD = "Еда";
    private static final String GROCERIES = "Продукты";

    private final UserSession session = new UserSession();
    private final CategoryService service = new CategoryService(session);

    @Test
    void shouldRejectNullSession() {
        assertThrows(NullPointerException.class, () -> new CategoryService(null));
    }

    @Test
    void shouldCreateIncomeCategory() {
        Wallet wallet = startSession();

        CategoryDto category = service.createCategory(SALARY, TransactionType.INCOME);

        assertStoredCategory(wallet, category, SALARY, TransactionType.INCOME);
    }

    @Test
    void shouldCreateExpenseCategory() {
        Wallet wallet = startSession();

        CategoryDto category = service.createCategory(FOOD, TransactionType.EXPENSE);

        assertStoredCategory(wallet, category, FOOD, TransactionType.EXPENSE);
    }

    @Test
    void shouldReturnNameNormalizedByWallet() {
        Wallet wallet = startSession();

        CategoryDto category = service.createCategory(" \tЕдА  ", TransactionType.EXPENSE);

        assertStoredCategory(wallet, category, "ЕдА", TransactionType.EXPENSE);
    }

    @Test
    void shouldRejectDuplicateNameIgnoringCase() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> service.createCategory("еДА", TransactionType.EXPENSE));
    }

    @Test
    void shouldRejectDuplicateNameAcrossTypes() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> service.createCategory(FOOD, TransactionType.INCOME));
    }

    @Test
    void shouldRejectNullName() {
        startSession();

        assertThrows(NullPointerException.class, () -> service.createCategory(null, TransactionType.EXPENSE));
        assertThrows(NullPointerException.class, () -> service.findCategoryByName(null));
    }

    @Test
    void shouldRejectEmptyAndWhitespaceOnlyNames() {
        startSession();

        assertThrows(IllegalArgumentException.class, () -> service.createCategory("", TransactionType.EXPENSE));
        assertThrows(IllegalArgumentException.class, () -> service.createCategory(" \t ", TransactionType.EXPENSE));
        assertThrows(IllegalArgumentException.class, () -> service.findCategoryByName(""));
        assertThrows(IllegalArgumentException.class, () -> service.findCategoryByName(" \t "));
    }

    @Test
    void shouldRejectNullType() {
        startSession();

        assertThrows(NullPointerException.class, () -> service.createCategory(FOOD, null));
    }

    @Test
    void shouldReturnEmptyCategoryList() {
        startSession();

        assertEquals(List.of(), service.getCategories());
    }

    @Test
    void shouldReturnAllCategoriesFromWallet() {
        Wallet wallet = startSession();
        Category salary = wallet.createCategory(SALARY, TransactionType.INCOME);
        Category food = wallet.createCategory(FOOD, TransactionType.EXPENSE);

        List<CategoryDto> categories = service.getCategories();

        assertEquals(2, categories.size());
        assertEquals(Set.of(CategoryDto.fromCategory(salary), CategoryDto.fromCategory(food)), Set.copyOf(categories));
    }

    @Test
    void shouldSortCategoriesByNameIgnoringCase() {
        startSession();
        CategoryDto zulu = service.createCategory("Zulu", TransactionType.EXPENSE);
        CategoryDto bravo = service.createCategory("Bravo", TransactionType.INCOME);
        CategoryDto alpha = service.createCategory("alpha", TransactionType.EXPENSE);

        assertEquals(List.of(alpha, bravo, zulu), service.getCategories());
    }

    @Test
    void shouldReturnUnmodifiableCategoryList() {
        startSession();
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        CategoryDto other = new CategoryDto(UUID.randomUUID(), SALARY, TransactionType.INCOME);
        List<CategoryDto> categories = service.getCategories();

        assertThrows(UnsupportedOperationException.class, () -> categories.add(other));
        assertThrows(UnsupportedOperationException.class, () -> categories.remove(food));

        assertEquals(List.of(food), categories);
        assertEquals(List.of(food), service.getCategories());
    }

    @Test
    void shouldReturnCategoryListSnapshot() {
        startSession();
        CategoryDto bravo = service.createCategory("Bravo", TransactionType.EXPENSE);
        List<CategoryDto> before = service.getCategories();

        CategoryDto alpha = service.createCategory("alpha", TransactionType.INCOME);

        assertEquals(List.of(bravo), before);
        assertEquals(List.of(alpha, bravo), service.getCategories());
    }

    @Test
    void shouldFindExistingCategoryByName() {
        Wallet wallet = startSession();
        Category category = wallet.createCategory(FOOD, TransactionType.EXPENSE);

        assertEquals(Optional.of(CategoryDto.fromCategory(category)), service.findCategoryByName(FOOD));
    }

    @Test
    void shouldFindCategoryIgnoringCaseAndSurroundingWhitespace() {
        startSession();
        CategoryDto category = service.createCategory(FOOD, TransactionType.EXPENSE);

        assertEquals(Optional.of(category), service.findCategoryByName(" \t еДА  "));
    }

    @Test
    void shouldReturnEmptyWhenCategoryIsMissing() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        assertTrue(service.findCategoryByName(SALARY).isEmpty());
    }

    @Test
    void shouldRequireActiveSessionBeforeValidatingArguments() {
        assertThrows(IllegalStateException.class, () -> service.createCategory(null, null));
        assertThrows(IllegalStateException.class, service::getCategories);
        assertThrows(IllegalStateException.class, () -> service.findCategoryByName(null));
    }

    @Test
    void shouldIsolateCategoriesWhenSwitchingUsers() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        session.start(alice);
        CategoryDto alicesCategory = service.createCategory(FOOD, TransactionType.EXPENSE);

        session.clear();
        session.start(bob);
        assertTrue(service.getCategories().isEmpty());
        assertTrue(service.findCategoryByName(FOOD).isEmpty());
        CategoryDto bobsCategory = service.createCategory(FOOD, TransactionType.INCOME);

        assertNotEquals(alicesCategory.id(), bobsCategory.id());
        assertEquals(List.of(bobsCategory), service.getCategories());
        assertEquals(Optional.of(bobsCategory), service.findCategoryByName(FOOD));
        session.clear();
        session.start(alice);
        assertEquals(List.of(alicesCategory), service.getCategories());
        assertEquals(Optional.of(alicesCategory), service.findCategoryByName(FOOD));
    }

    @Test
    void shouldRejectCategoryOperationsAfterSessionEnds() {
        Wallet wallet = startSession();
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        session.clear();

        assertThrows(IllegalStateException.class, () -> service.createCategory(SALARY, TransactionType.INCOME));
        assertThrows(IllegalStateException.class, service::getCategories);
        assertThrows(IllegalStateException.class, () -> service.findCategoryByName(FOOD));

        assertEquals(Set.of(food.id()), wallet.getCategories().keySet());
    }

    @Test
    void shouldPreserveCategoriesAfterFailedCreation() {
        Wallet wallet = startSession();
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        CategoryDto salary = service.createCategory(SALARY, TransactionType.INCOME);
        List<CategoryDto> before = service.getCategories();

        assertThrows(IllegalArgumentException.class, () -> service.createCategory("  ЕДА  ", TransactionType.INCOME));

        assertEquals(before, service.getCategories());
        assertEquals(Set.of(food.id(), salary.id()), wallet.getCategories().keySet());
        assertStoredCategory(wallet, food, FOOD, TransactionType.EXPENSE);
        assertStoredCategory(wallet, salary, SALARY, TransactionType.INCOME);
    }

    @Test
    void shouldRenameCategoryAndReturnUpdatedDto() {
        Wallet wallet = startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        CategoryDto renamed = service.renameCategory(FOOD, GROCERIES);

        assertStoredCategory(wallet, renamed, GROCERIES, TransactionType.EXPENSE);
        assertEquals(Optional.of(renamed), service.findCategoryByName(GROCERIES));
    }

    @Test
    void shouldPreserveIdAndTypeWhenRenaming() {
        startSession();
        CategoryDto original = service.createCategory(SALARY, TransactionType.INCOME);

        CategoryDto renamed = service.renameCategory(SALARY, "Основной доход");

        assertEquals(original.id(), renamed.id());
        assertEquals(original.type(), renamed.type());
    }

    @Test
    void shouldStopFindingCategoryByOldNameAfterRename() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        service.renameCategory(FOOD, GROCERIES);

        assertTrue(service.findCategoryByName(FOOD).isEmpty());
    }

    @Test
    void shouldFindOldNameIgnoringCaseAndSurroundingWhitespaceWhenRenaming() {
        startSession();
        CategoryDto original = service.createCategory(FOOD, TransactionType.EXPENSE);

        CategoryDto renamed = service.renameCategory(" \t еДА  ", GROCERIES);

        assertEquals(new CategoryDto(original.id(), GROCERIES, original.type()), renamed);
    }

    @Test
    void shouldNormalizeNewNameWhenRenaming() {
        Wallet wallet = startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        CategoryDto renamed = service.renameCategory(FOOD, " \tПрОдукты  ");

        assertStoredCategory(wallet, renamed, "ПрОдукты", TransactionType.EXPENSE);
    }

    @Test
    void shouldAllowRenamingCategoryToSameName() {
        startSession();
        CategoryDto original = service.createCategory(FOOD, TransactionType.EXPENSE);

        assertEquals(original, service.renameCategory(FOOD, FOOD));
        assertEquals(List.of(original), service.getCategories());
    }

    @Test
    void shouldAllowChangingOnlyCaseOfCategoryName() {
        startSession();
        CategoryDto original = service.createCategory(FOOD, TransactionType.EXPENSE);

        CategoryDto renamed = service.renameCategory(FOOD, "ЕДА");

        assertEquals(new CategoryDto(original.id(), "ЕДА", original.type()), renamed);
        assertEquals(Optional.of(renamed), service.findCategoryByName(FOOD));
    }

    @Test
    void shouldRejectRenameOfMissingCategoryBeforeValidatingNewName() {
        startSession();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.renameCategory(FOOD, GROCERIES));
        assertEquals("Category not found: " + FOOD, exception.getMessage());
        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, null));
    }

    @Test
    void shouldRejectNameTakenByCategoryOfSameTypeWhenRenaming() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);
        service.createCategory(GROCERIES, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, "  ПРОДУКТЫ  "));
    }

    @Test
    void shouldRejectNameTakenByCategoryOfDifferentTypeWhenRenaming() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);
        service.createCategory(SALARY, TransactionType.INCOME);

        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, SALARY));
    }

    @Test
    void shouldRejectNullOldNameWhenRenaming() {
        startSession();

        assertThrows(NullPointerException.class, () -> service.renameCategory(null, GROCERIES));
    }

    @Test
    void shouldRejectNullNewNameWhenRenamingExistingCategory() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(NullPointerException.class, () -> service.renameCategory(FOOD, null));
    }

    @Test
    void shouldRejectEmptyAndWhitespaceOnlyNamesWhenRenaming() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);

        assertThrows(IllegalArgumentException.class, () -> service.renameCategory("", GROCERIES));
        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(" \t ", GROCERIES));
        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, ""));
        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, " \t "));
    }

    @Test
    void shouldPreserveCategoriesAfterFailedRename() {
        Wallet wallet = startSession();
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        CategoryDto salary = service.createCategory(SALARY, TransactionType.INCOME);
        List<CategoryDto> before = service.getCategories();

        assertThrows(IllegalArgumentException.class, () -> service.renameCategory(FOOD, "  зарплата  "));

        assertEquals(before, service.getCategories());
        assertEquals(Set.of(food.id(), salary.id()), wallet.getCategories().keySet());
        assertStoredCategory(wallet, food, FOOD, TransactionType.EXPENSE);
        assertStoredCategory(wallet, salary, SALARY, TransactionType.INCOME);
    }

    @Test
    void shouldKeepTransactionsAndBudgetLinkedAfterRename() {
        Wallet wallet = startSession();
        FinanceService financeService = new FinanceService(session);
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        BigDecimal limit = new BigDecimal("4000");
        BigDecimal spent = new BigDecimal("800");
        wallet.setBudget(food.id(), limit);
        Transaction expense = financeService.addExpense(spent, FOOD);

        CategoryDto renamed = service.renameCategory(FOOD, GROCERIES);

        assertEquals(food.id(), renamed.id());
        assertEquals(food.id(), expense.getCategoryId());
        assertEquals(List.of(expense), financeService.getTransactions());
        Budget budget = wallet.findBudgetByCategoryId(food.id()).orElseThrow();
        assertEquals(food.id(), budget.getCategoryId());
        assertEquals(limit, budget.getLimit());
        assertEquals(spent, wallet.getSpentAmount(food.id()));
        assertEquals(new BigDecimal("3200"), wallet.getRemainingBudget(food.id()));

        Transaction nextExpense = financeService.addExpense(new BigDecimal("200"), GROCERIES);

        assertEquals(food.id(), nextExpense.getCategoryId());
        assertEquals(List.of(expense, nextExpense), financeService.getTransactions());
        assertEquals(new BigDecimal("3000"), wallet.getRemainingBudget(food.id()));
    }

    @Test
    void shouldKeepPreviouslyReturnedDtoUnchangedAfterRename() {
        startSession();
        service.createCategory(FOOD, TransactionType.EXPENSE);
        CategoryDto before = service.findCategoryByName(FOOD).orElseThrow();

        CategoryDto after = service.renameCategory(FOOD, GROCERIES);

        assertEquals(FOOD, before.name());
        assertEquals(GROCERIES, after.name());
        assertEquals(before.id(), after.id());
    }

    @Test
    void shouldRejectRenameWithoutActiveSessionAndAfterLogout() {
        assertThrows(IllegalStateException.class, () -> service.renameCategory(null, null));
        Wallet wallet = startSession();
        CategoryDto food = service.createCategory(FOOD, TransactionType.EXPENSE);
        session.clear();

        assertThrows(IllegalStateException.class, () -> service.renameCategory(FOOD, GROCERIES));

        assertStoredCategory(wallet, food, FOOD, TransactionType.EXPENSE);
        assertTrue(wallet.findCategoryByName(GROCERIES).isEmpty());
    }

    @Test
    void shouldRenameOnlyCategoryOfCurrentUser() {
        User alice = User.create("alice", PASSWORD_HASH);
        User bob = User.create("bob", PASSWORD_HASH);
        session.start(alice);
        CategoryDto alicesCategory = service.createCategory(FOOD, TransactionType.EXPENSE);
        session.clear();
        session.start(bob);
        CategoryDto bobsCategory = service.createCategory(FOOD, TransactionType.EXPENSE);

        CategoryDto renamed = service.renameCategory(FOOD, GROCERIES);

        assertEquals(bobsCategory.id(), renamed.id());
        assertEquals(Optional.of(renamed), service.findCategoryByName(GROCERIES));
        assertTrue(service.findCategoryByName(FOOD).isEmpty());
        session.clear();
        session.start(alice);
        assertEquals(Optional.of(alicesCategory), service.findCategoryByName(FOOD));
        assertTrue(service.findCategoryByName(GROCERIES).isEmpty());
    }

    private Wallet startSession() {
        User user = User.create("alice", PASSWORD_HASH);
        session.start(user);
        return user.getWallet();
    }

    private static void assertStoredCategory(Wallet wallet, CategoryDto dto, String name, TransactionType type) {
        Category stored = wallet.findCategoryById(dto.id()).orElseThrow();
        assertEquals(new CategoryDto(stored.getId(), name, type), dto);
        assertEquals(name, stored.getName());
        assertEquals(type, stored.getType());
    }
}

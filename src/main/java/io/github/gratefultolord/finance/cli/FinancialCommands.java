package io.github.gratefultolord.finance.cli;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.gratefultolord.finance.application.dto.BudgetSummary;
import io.github.gratefultolord.finance.application.dto.CategoryDto;
import io.github.gratefultolord.finance.application.dto.CategoryStatistics;
import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialNotification;
import io.github.gratefultolord.finance.application.dto.StatisticsResult;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.port.StatePersistence;
import io.github.gratefultolord.finance.application.service.BudgetService;
import io.github.gratefultolord.finance.application.service.CategoryService;
import io.github.gratefultolord.finance.application.service.FinanceService;
import io.github.gratefultolord.finance.application.service.NotificationService;
import io.github.gratefultolord.finance.application.service.StatisticsService;
import io.github.gratefultolord.finance.core.model.BudgetStatus;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;

import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatAmount;
import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatBudgetStatus;
import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatDateTime;
import static io.github.gratefultolord.finance.cli.ConsoleFormatter.formatTransactionType;

public final class FinancialCommands {
    private static final String ACTION_PROMPT = "Выберите действие: ";

    private final ConsoleIO io;
    private final ConsoleInput input;
    private final FinanceService financeService;
    private final CategoryService categoryService;
    private final BudgetService budgetService;
    private final StatisticsService statisticsService;
    private final NotificationService notificationService;
    private final StatePersistence persistence;

    public FinancialCommands(ConsoleIO io, FinanceService financeService, CategoryService categoryService,
                             BudgetService budgetService, StatisticsService statisticsService,
                             NotificationService notificationService) {
        this(io, financeService, categoryService, budgetService, statisticsService, notificationService,
                StatePersistence.NONE);
    }

    public FinancialCommands(ConsoleIO io, FinanceService financeService, CategoryService categoryService,
                             BudgetService budgetService, StatisticsService statisticsService,
                             NotificationService notificationService, StatePersistence persistence) {
        this.io = Objects.requireNonNull(io, "io must not be null");
        this.financeService = Objects.requireNonNull(financeService, "financeService must not be null");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService must not be null");
        this.budgetService = Objects.requireNonNull(budgetService, "budgetService must not be null");
        this.statisticsService = Objects.requireNonNull(statisticsService, "statisticsService must not be null");
        this.notificationService = Objects.requireNonNull(notificationService, "notificationService must not be null");
        this.persistence = Objects.requireNonNull(persistence, "persistence must not be null");
        this.input = new ConsoleInput(io);
    }

    public void addIncome() {
        addTransaction(TransactionType.INCOME);
    }

    public void addExpense() {
        addTransaction(TransactionType.EXPENSE);
    }

    public void showFinanceSummary() {
        FinanceSummary summary = financeService.getSummary();
        io.println("=== Финансовая сводка ===");
        io.println();
        io.println("Общие доходы: " + formatAmount(summary.totalIncome()));
        io.println("Общие расходы: " + formatAmount(summary.totalExpenses()));
        io.println("Баланс: " + formatAmount(summary.balance()));
    }

    public void showTransactionHistory() {
        io.println("=== История транзакций ===");
        io.println();
        printTransactions(financeService.getTransactions(), categoryService.getCategories());
    }

    public void manageCategories() {
        while (true) {
            io.print("""
                    === Управление категориями ===

                    1. Показать категории
                    2. Создать категорию
                    3. Переименовать категорию
                    0. Назад

                    """);
            switch (input.readInt(ACTION_PROMPT, 0, 3)) {
                case 0 -> { return; }
                case 1 -> printCategories(categoryService.getCategories());
                case 2 -> promptForCategory();
                case 3 -> renameCategory();
            }
        }
    }

    public void manageBudgets() {
        while (true) {
            io.print("""
                    === Управление бюджетами ===

                    1. Установить или изменить бюджет
                    2. Показать все бюджеты
                    3. Показать бюджет конкретной категории
                    0. Назад

                    """);
            switch (input.readInt(ACTION_PROMPT, 0, 3)) {
                case 0 -> { return; }
                case 1 -> setBudget();
                case 2 -> showAllBudgets();
                case 3 -> chooseExpenseCategory().ifPresent(this::showBudget);
            }
        }
    }

    public void showStatistics() {
        while (true) {
            io.print("""
                    === Статистика ===

                    1. Отфильтрованная история транзакций
                    2. Финансовая сводка по фильтру
                    3. Статистика по категориям
                    0. Назад

                    """);
            int action = input.readInt(ACTION_PROMPT, 0, 3);
            if (action == 0) {
                return;
            }
            List<CategoryDto> categories = categoryService.getCategories();
            TransactionFilter filter = readFilter(categories);
            switch (action) {
                case 1 -> showFilteredHistory(filter, categories);
                case 2 -> showFilteredSummary(filter);
                case 3 -> showCategoryStatistics(filter);
            }
        }
    }

    public void showNotifications() {
        printNotifications(true);
    }

    private void addTransaction(TransactionType type) {
        List<CategoryDto> categories = categoriesOfType(type);
        if (categories.isEmpty()) {
            io.println("Нет подходящих категорий для операции «" + formatTransactionType(type) + "».");
            if (!input.readConfirmation("Создать категорию? (да/нет): ")) {
                return;
            }
            Optional<CategoryDto> created = createCategory(input.readNonBlank("Название категории: "), type);
            if (created.isEmpty()) {
                return;
            }
            categories = List.of(created.orElseThrow());
        }
        Optional<CategoryDto> selected = chooseCategory(categories);
        if (selected.isEmpty()) {
            return;
        }
        String category = selected.orElseThrow().name();
        BigDecimal amount = input.readPositiveAmount("Сумма: ");
        try {
            if (type == TransactionType.INCOME) {
                financeService.addIncome(amount, category);
            } else {
                financeService.addExpense(amount, category);
            }
        } catch (IllegalArgumentException error) {
            if (!"amount must be positive".equals(error.getMessage())) {
                throw error;
            }
            io.println("Сумма должна быть положительной.");
            return;
        }
        persistence.save();
        io.println(type == TransactionType.INCOME ? "Доход добавлен." : "Расход добавлен.");
        printNotifications(false);
    }

    private List<CategoryDto> categoriesOfType(TransactionType type) {
        return categoryService.getCategories().stream().filter(category -> category.type() == type).toList();
    }

    private Optional<CategoryDto> chooseCategory(List<CategoryDto> categories) {
        if (categories.isEmpty()) {
            io.println("Категорий пока нет.");
            return Optional.empty();
        }
        for (int i = 0; i < categories.size(); i++) {
            io.println((i + 1) + ". " + categoryLabel(categories.get(i)));
        }
        io.println("0. Отмена");
        int choice = input.readInt("Выберите категорию: ", 0, categories.size());
        return choice == 0 ? Optional.empty() : Optional.of(categories.get(choice - 1));
    }

    private void printCategories(List<CategoryDto> categories) {
        if (categories.isEmpty()) {
            io.println("Категорий пока нет.");
            return;
        }
        for (CategoryDto category : categories) {
            io.println(categoryLabel(category));
        }
    }

    private String categoryLabel(CategoryDto category) {
        return category.name() + " | " + formatTransactionType(category.type());
    }

    private void promptForCategory() {
        String name = input.readNonBlank("Название категории: ");
        io.println("1. Доход");
        io.println("2. Расход");
        io.println("0. Отмена");
        int type = input.readInt("Выберите тип категории: ", 0, 2);
        if (type != 0) {
            createCategory(name, type == 1 ? TransactionType.INCOME : TransactionType.EXPENSE);
        }
    }

    private Optional<CategoryDto> createCategory(String name, TransactionType type) {
        CategoryDto category;
        try {
            category = categoryService.createCategory(name, type);
        } catch (IllegalArgumentException error) {
            printCategoryError(error);
            return Optional.empty();
        }
        persistence.save();
        io.println("Категория «" + category.name() + "» создана.");
        return Optional.of(category);
    }

    private void renameCategory() {
        Optional<CategoryDto> selected = chooseCategory(categoryService.getCategories());
        if (selected.isEmpty()) {
            return;
        }
        String oldName = selected.orElseThrow().name();
        String newName = input.readNonBlank("Новое название: ");
        CategoryDto renamed;
        try {
            renamed = categoryService.renameCategory(oldName, newName);
        } catch (IllegalArgumentException error) {
            printCategoryError(error);
            return;
        }
        persistence.save();
        io.println("Категория «" + oldName + "» переименована в «" + renamed.name() + "».");
    }

    private void printCategoryError(IllegalArgumentException error) {
        String message = Objects.toString(error.getMessage(), "");
        if (message.startsWith("category name already exists: ")) {
            io.println("Категория с таким названием уже существует.");
        } else if (message.equals("name must not be blank")) {
            io.println("Название категории не должно быть пустым.");
        } else {
            throw error;
        }
    }

    private void printTransactions(List<Transaction> transactions, List<CategoryDto> categories) {
        if (transactions.isEmpty()) {
            io.println("Транзакций нет.");
            return;
        }
        Map<UUID, String> names = categories.stream().collect(Collectors.toMap(CategoryDto::id, CategoryDto::name));
        for (Transaction transaction : transactions) {
            String name = names.get(transaction.getCategoryId());
            if (name == null) {
                throw new IllegalStateException("Нет категории для транзакции " + transaction.getId());
            }
            io.println("%s | %s | %s | %s".formatted(formatDateTime(transaction.getCreatedAt()),
                    formatTransactionType(transaction.getType()), name, formatAmount(transaction.getAmount())));
        }
    }

    private Optional<CategoryDto> chooseExpenseCategory() {
        List<CategoryDto> categories = categoriesOfType(TransactionType.EXPENSE);
        if (categories.isEmpty()) {
            io.println("Сначала создайте расходную категорию.");
            return Optional.empty();
        }
        return chooseCategory(categories);
    }

    private void setBudget() {
        Optional<CategoryDto> selected = chooseExpenseCategory();
        if (selected.isEmpty()) {
            return;
        }
        String name = selected.orElseThrow().name();
        BigDecimal limit = input.readPositiveAmount("Лимит бюджета: ");
        try {
            budgetService.setBudget(name, limit);
        } catch (IllegalArgumentException error) {
            if (!"limit must be positive".equals(error.getMessage())) {
                throw error;
            }
            io.println("Лимит бюджета должен быть положительным.");
            return;
        }
        persistence.save();
        BudgetSummary summary = budgetService.findBudgetSummary(name)
                .orElseThrow(() -> new IllegalStateException("Бюджет не найден после сохранения: " + name));
        io.println("Бюджет сохранён.");
        printBudget(summary);
        printNotifications(false);
    }

    private void showAllBudgets() {
        List<BudgetSummary> budgets = budgetService.getBudgetSummaries();
        if (budgets.isEmpty()) {
            io.println("Бюджеты пока не установлены.");
            return;
        }
        budgets.forEach(this::printBudget);
    }

    private void showBudget(CategoryDto category) {
        budgetService.findBudgetSummary(category.name()).ifPresentOrElse(this::printBudget,
                () -> io.println("Для категории «" + category.name() + "» бюджет не установлен."));
    }

    private void printBudget(BudgetSummary budget) {
        BudgetStatus status = BudgetStatus.evaluate(budget.limit(), budget.spent());
        io.println("%s | Лимит: %s | Потрачено: %s | Остаток: %s | %s".formatted(
                budget.categoryName(), formatAmount(budget.limit()), formatAmount(budget.spent()),
                formatAmount(budget.remaining()), formatBudgetStatus(status)));
    }

    private TransactionFilter readFilter(List<CategoryDto> categories) {
        LocalDate from;
        LocalDate to;
        while (true) {
            from = input.readOptionalDate("Начальная дата (ГГГГ-ММ-ДД или Enter): ").orElse(null);
            to = input.readOptionalDate("Конечная дата (ГГГГ-ММ-ДД или Enter): ").orElse(null);
            if (from == null || to == null || !from.isAfter(to)) {
                break;
            }
            io.println("Начальная дата не может быть позже конечной.");
        }
        TransactionType type = input.readOptionalTransactionType(
                "Тип операции (0 или Enter — все, 1 — доход, 2 — расход): ").orElse(null);
        printCategories(categories);
        io.println("1. Ввести названия через запятую");
        io.println("2. Ввести точные названия по одному на строку");
        int mode = input.readInt("Режим ввода категорий: ", 1, 2);
        Set<String> names = mode == 1
                ? input.readCategoryNames("Названия категорий через запятую (Enter — все): ")
                : readExactCategoryNames();
        return new TransactionFilter(from, to, type, names);
    }

    private Set<String> readExactCategoryNames() {
        Set<String> names = new HashSet<>();
        while (true) {
            String name = io.readLine("Точное название категории (Enter — завершить ввод): ").strip();
            if (name.isEmpty()) {
                return names;
            }
            names.add(name);
        }
    }

    private void showFilteredHistory(TransactionFilter filter, List<CategoryDto> categories) {
        StatisticsResult<List<Transaction>> result = statisticsService.getTransactionsWithWarnings(filter);
        io.println("=== Отфильтрованная история транзакций ===");
        printTransactions(result.data(), categories);
        printWarnings(result.missingCategoryNames());
    }

    private void showFilteredSummary(TransactionFilter filter) {
        StatisticsResult<FinanceSummary> result = statisticsService.getSummaryWithWarnings(filter);
        FinanceSummary summary = result.data();
        io.println("=== Финансовая сводка по фильтру ===");
        io.println("Доходы выборки: " + formatAmount(summary.totalIncome()));
        io.println("Расходы выборки: " + formatAmount(summary.totalExpenses()));
        io.println("Финансовый результат выборки: " + formatAmount(summary.balance()));
        printWarnings(result.missingCategoryNames());
    }

    private void showCategoryStatistics(TransactionFilter filter) {
        StatisticsResult<List<CategoryStatistics>> result = statisticsService.getCategoryStatisticsWithWarnings(filter);
        io.println("=== Статистика по категориям ===");
        if (result.data().isEmpty()) {
            io.println("В выборке нет операций по категориям.");
        }
        for (CategoryStatistics category : result.data()) {
            io.println("%s | %s | %s".formatted(category.categoryName(), formatTransactionType(category.type()),
                    formatAmount(category.totalAmount())));
        }
        printWarnings(result.missingCategoryNames());
    }

    private void printWarnings(Set<String> missingNames) {
        if (!missingNames.isEmpty()) {
            String names = missingNames.stream().sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
                    .collect(Collectors.joining(", "));
            io.println("Предупреждение: категории не найдены: " + names + ".");
        }
    }

    private void printNotifications(boolean showEmptyMessage) {
        List<FinancialNotification> notifications = notificationService.getNotifications();
        if (notifications.isEmpty()) {
            if (showEmptyMessage) {
                io.println("Активных финансовых оповещений нет.");
            }
            return;
        }
        io.println("=== Финансовые оповещения ===");
        for (FinancialNotification notification : notifications) {
            io.println(ConsoleFormatter.formatNotification(notification));
        }
    }
}

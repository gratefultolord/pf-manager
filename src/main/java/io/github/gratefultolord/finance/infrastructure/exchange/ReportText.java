package io.github.gratefultolord.finance.infrastructure.exchange;

import java.util.Set;
import java.util.stream.Collectors;

import io.github.gratefultolord.finance.application.dto.BalanceNotification;
import io.github.gratefultolord.finance.application.dto.BudgetNotification;
import io.github.gratefultolord.finance.application.dto.FinancialReport;
import io.github.gratefultolord.finance.application.port.DataExchangeException;
import io.github.gratefultolord.finance.core.model.TransactionType;

import static io.github.gratefultolord.finance.infrastructure.storage.JsonWalletExchange.MAX_FILE_BYTES;

final class ReportText {
    private ReportText() {
    }

    static String render(FinancialReport report) {
        var filter = report.filter();
        var summary = report.selection();
        StringBuilder text = new StringBuilder();
        append(text, """
                Финансовая статистика

                === Отфильтрованные данные ===
                Начало периода: %s
                Конец периода: %s
                Тип операции: %s
                Категории: %s
                Доходы выборки: %s
                Расходы выборки: %s
                Финансовый результат выборки: %s

                Статистика по категориям:
                """.formatted(filter.from() == null ? "без ограничения" : filter.from(),
                filter.to() == null ? "без ограничения" : filter.to(),
                filter.type() == null ? "все" : type(filter.type()),
                filter.categoryNames().isEmpty() ? "все" : names(filter.categoryNames()),
                summary.totalIncome().toPlainString(), summary.totalExpenses().toPlainString(),
                summary.balance().toPlainString()));
        if (report.categories().isEmpty()) {
            append(text, "Нет операций в выборке.\n");
        }
        report.categories().forEach(category -> append(text, "%s | %s | %s%n".formatted(
                name(category.categoryName()), type(category.type()), category.totalAmount().toPlainString())));
        if (!report.missingCategories().isEmpty()) {
            append(text, "Предупреждение: категории не найдены: " + names(report.missingCategories()) + "\n");
        }

        append(text, "\n=== Актуальное состояние кошелька ===\nОбщий баланс: "
                + report.balance().toPlainString() + "\n\nБюджетные сводки:\n");
        if (report.budgets().isEmpty()) {
            append(text, "Бюджеты не установлены.\n");
        }
        report.budgets().forEach(budget -> append(text, "%s | Лимит: %s | Потрачено: %s | Остаток: %s%n".formatted(
                name(budget.categoryName()), budget.limit().toPlainString(), budget.spent().toPlainString(),
                budget.remaining().toPlainString())));
        append(text, "\nАктивные финансовые оповещения:\n");
        if (report.notifications().isEmpty()) {
            append(text, "Нет активных оповещений.\n");
        }
        for (var notification : report.notifications()) {
            String description = switch (notification) {
                case BalanceNotification balance -> switch (balance.status()) {
                    case NEGATIVE -> "Отрицательный баланс";
                    case ZERO -> "Нулевой баланс";
                    case POSITIVE -> "Положительный баланс";
                } + ": " + balance.balance().toPlainString();
                case BudgetNotification budget -> "Бюджет " + name(budget.categoryName()) + " — " + switch (budget.status()) {
                    case NORMAL -> "В пределах лимита";
                    case APPROACHING_LIMIT -> "Приближение к лимиту";
                    case LIMIT_REACHED -> "Лимит исчерпан";
                    case LIMIT_EXCEEDED -> "Лимит превышен";
                };
            };
            append(text, description + "\n");
        }
        return text.toString();
    }

    private static void append(StringBuilder text, String section) {
        // UTF-8 uses at least one byte per UTF-16 code unit. The writer checks the exact byte size.
        if (section.length() > MAX_FILE_BYTES - text.length()) {
            throw new DataExchangeException("Размер отчёта превышает 16 МиБ.");
        }
        text.append(section);
    }

    private static String type(TransactionType type) {
        return type == TransactionType.INCOME ? "Доход" : "Расход";
    }

    private static String names(Set<String> names) {
        return names.stream().sorted()
                .map(ReportText::name).collect(Collectors.joining(", "));
    }

    private static String name(String value) {
        return "«" + value.replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n") + "»";
    }
}

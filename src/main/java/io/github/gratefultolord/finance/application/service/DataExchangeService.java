package io.github.gratefultolord.finance.application.service;

import java.nio.file.Path;
import java.util.Objects;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.dto.FinancialReport;
import io.github.gratefultolord.finance.application.dto.TransactionFilter;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles;
import io.github.gratefultolord.finance.application.port.DataExchangeFiles.Format;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.User;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class DataExchangeService {
    private final UserSession session;
    private final DataExchangeFiles files;
    private final StatisticsService statistics;
    private final FinanceService finance;
    private final BudgetService budgets;
    private final NotificationService notifications;

    public DataExchangeService(UserSession session, DataExchangeFiles files, StatisticsService statistics,
                               FinanceService finance, BudgetService budgets, NotificationService notifications) {
        this.session = Objects.requireNonNull(session);
        this.files = Objects.requireNonNull(files);
        this.statistics = Objects.requireNonNull(statistics);
        this.finance = Objects.requireNonNull(finance);
        this.budgets = Objects.requireNonNull(budgets);
        this.notifications = Objects.requireNonNull(notifications);
    }

    public boolean outputExists(Path file) {
        session.requireCurrentUser();
        return files.outputExists(file);
    }

    public void exportWallet(Path file, Format format, boolean replace) {
        files.writeWallet(file, format, session.requireCurrentUser().getWallet(), replace);
    }

    public PreparedImport prepareImport(Path file, Format format) {
        User user = session.requireCurrentUser();
        Wallet prepared = new Wallet(user.getWallet().getId());
        prepared.replaceContentsFrom(files.readWallet(file, format));
        files.validateStorable(prepared, file);
        return new PreparedImport(user, prepared);
    }

    /** Applies a validated preview for its original account. The caller coordinates durable publication. */
    public void applyImport(PreparedImport prepared) {
        User user = session.requireCurrentUser();
        if (Objects.requireNonNull(prepared).owner != user) {
            throw new IllegalStateException("Prepared import belongs to another account");
        }
        user.getWallet().replaceContentsFrom(prepared.wallet);
    }

    public void exportReport(Path file, TransactionFilter filter, boolean replace) {
        session.requireCurrentUser();
        var summary = statistics.getSummaryWithWarnings(filter);
        var categories = statistics.getCategoryStatisticsWithWarnings(filter);
        var report = new FinancialReport(filter, summary.data(), categories.data(), summary.missingCategoryNames(),
                finance.getSummary().balance(), budgets.getBudgetSummaries(), notifications.getNotifications());
        files.writeReport(file, report, replace);
    }

    public static final class PreparedImport {
        private final User owner;
        private final Wallet wallet;
        private final ImportPreview preview;

        private PreparedImport(User owner, Wallet wallet) {
            this.owner = owner;
            this.wallet = wallet;
            this.preview = new ImportPreview(wallet.getCategories().size(), wallet.getTransactions().size(),
                    wallet.getBudgets().size(), FinanceSummary.fromTotals(wallet.getTransactionTotals()));
        }

        public ImportPreview preview() {
            return preview;
        }
    }

    public record ImportPreview(int categories, int transactions, int budgets, FinanceSummary totals) { }
}

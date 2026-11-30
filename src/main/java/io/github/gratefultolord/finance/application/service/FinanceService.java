package io.github.gratefultolord.finance.application.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import io.github.gratefultolord.finance.application.dto.FinanceSummary;
import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
import io.github.gratefultolord.finance.application.session.UserSession;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.Wallet;

public final class FinanceService {
    private final UserSession session;
    private final WalletMutation mutation;

    public FinanceService(UserSession session) {
        this(session, WalletMutation.IN_MEMORY);
    }

    public FinanceService(UserSession session, WalletStorageValidator validator) {
        this(session, new WalletMutation(validator));
    }

    private FinanceService(UserSession session, WalletMutation mutation) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.mutation = mutation;
    }

    public Transaction addIncome(BigDecimal amount, String categoryName) {
        return addTransaction(amount, categoryName, TransactionType.INCOME);
    }

    public Transaction addExpense(BigDecimal amount, String categoryName) {
        return addTransaction(amount, categoryName, TransactionType.EXPENSE);
    }

    public FinanceSummary getSummary() {
        return FinanceSummary.fromTotals(requireWallet().getTransactionTotals());
    }

    public List<Transaction> getTransactions() {
        return requireWallet().getTransactions();
    }

    private Transaction addTransaction(BigDecimal amount, String categoryName, TransactionType type) {
        Wallet wallet = requireWallet();
        Category category = wallet.findCategoryByName(categoryName)
                .orElseThrow(() -> new IllegalArgumentException("Category not found: " + categoryName));
        return mutation.apply(wallet, candidate -> candidate.createTransaction(amount, type, category.getId()));
    }

    private Wallet requireWallet() {
        return session.requireCurrentUser().getWallet();
    }
}

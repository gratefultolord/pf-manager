package io.github.gratefultolord.finance.infrastructure.storage;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.gratefultolord.finance.core.model.Budget;
import io.github.gratefultolord.finance.core.model.Category;
import io.github.gratefultolord.finance.core.model.Transaction;
import io.github.gratefultolord.finance.core.model.TransactionType;
import io.github.gratefultolord.finance.core.model.Wallet;
import io.github.gratefultolord.finance.core.repository.WalletStorage;

/** UTF-8 wallet storage. Financial data is unencrypted and depends on operating-system access controls. */
public final class JsonWalletStorage implements WalletStorage {
    private final Path directory;

    public JsonWalletStorage(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory must not be null");
    }

    @Override
    public void save(Wallet wallet) {
        Objects.requireNonNull(wallet, "wallet must not be null");
        Path file = fileFor(wallet.getId());
        StorageJson.writeDocument(file, toDocument(wallet, file));
    }

    /** Checks the actual storage representation without writing any files. */
    public static void validateStorable(Wallet wallet) {
        validateStorable(Path.of(wallet.getId() + ".json"), wallet);
    }

    static void validateStorable(Path diagnosticPath, Wallet wallet) {
        StorageJson.encodeDocument(diagnosticPath, toDocument(wallet, diagnosticPath));
    }

    @Override
    public Optional<Wallet> load(UUID walletId) {
        Path file = fileFor(Objects.requireNonNull(walletId, "walletId must not be null"));
        return StorageJson.readDocument(file).map(document -> restoreWallet(document, file, walletId));
    }

    private Path fileFor(UUID walletId) {
        return directory.resolve(walletId + ".json");
    }

    static ObjectNode toDocument(Wallet wallet, Path file) {
        ObjectNode document = StorageJson.newDocument().put("id", wallet.getId().toString());
        ArrayNode categories = document.putArray("categories");
        wallet.getCategories().values().stream().sorted(Comparator.comparing(Category::getId))
                .forEach(category -> categories.addObject()
                        .put("id", category.getId().toString())
                        .put("name", category.getName())
                        .put("type", category.getType().name()));

        ArrayNode transactions = document.putArray("transactions");
        for (Transaction transaction : wallet.getTransactions()) {
            transactions.addObject()
                    .put("id", transaction.getId().toString())
                    .put("amount", StorageJson.checkedAmount(transaction.getAmount(), file))
                    .put("type", transaction.getType().name())
                    .put("categoryId", transaction.getCategoryId().toString())
                    .putPOJO("createdAt", transaction.getCreatedAt());
        }

        ArrayNode budgets = document.putArray("budgets");
        wallet.getBudgets().values().stream().sorted(Comparator.comparing(Budget::getCategoryId))
                .forEach(budget -> budgets.addObject()
                        .put("categoryId", budget.getCategoryId().toString())
                        .put("limit", StorageJson.checkedAmount(budget.getLimit(), file)));
        return document;
    }

    static Wallet restoreWallet(JsonNode document, Path file, UUID requestedId) {
        StorageJson.requireFields(document, file, "schemaVersion", "id", "categories", "transactions", "budgets");
        UUID id = StorageJson.uuid(document, "id", file);
        if (!id.equals(requestedId)) {
            throw StorageJson.invalid(file, "wallet ID does not match the requested ID");
        }
        Wallet wallet = new Wallet(id);
        restoreCategories(wallet, StorageJson.array(document, "categories", file), file);
        restoreTransactions(wallet, StorageJson.array(document, "transactions", file), file);
        restoreBudgets(wallet, StorageJson.array(document, "budgets", file), file);
        return wallet;
    }

    private static void restoreCategories(Wallet wallet, JsonNode categories, Path file) {
        for (int index = 0; index < categories.size(); index++) {
            JsonNode category = categories.get(index);
            StorageJson.requireFields(category, file, "id", "name", "type");
            UUID id = StorageJson.uuid(category, "id", file);
            String name = StorageJson.text(category, "name", file);
            TransactionType type = type(category, file);
            try {
                wallet.addCategory(new Category(id, name, type));
            } catch (IllegalArgumentException error) {
                throw StorageJson.domainViolation(file, "invalid or duplicate category at categories[" + index + "]");
            }
        }
    }

    private static void restoreTransactions(Wallet wallet, JsonNode transactions, Path file) {
        for (int index = 0; index < transactions.size(); index++) {
            JsonNode transaction = transactions.get(index);
            StorageJson.requireFields(transaction, file, "id", "amount", "type", "categoryId", "createdAt");
            UUID id = StorageJson.uuid(transaction, "id", file);
            BigDecimal amount = StorageJson.decimal(transaction, "amount", file);
            TransactionType type = type(transaction, file);
            UUID categoryId = StorageJson.uuid(transaction, "categoryId", file);
            LocalDateTime createdAt = dateTime(transaction, file);
            try {
                wallet.addTransaction(new Transaction(id, amount, type, categoryId, createdAt));
            } catch (IllegalArgumentException error) {
                throw StorageJson.domainViolation(file, "invalid transaction or category link at transactions[" + index + "]");
            }
        }
    }

    private static void restoreBudgets(Wallet wallet, JsonNode budgets, Path file) {
        Set<UUID> budgetedCategories = new HashSet<>();
        for (int index = 0; index < budgets.size(); index++) {
            JsonNode budget = budgets.get(index);
            StorageJson.requireFields(budget, file, "categoryId", "limit");
            UUID categoryId = StorageJson.uuid(budget, "categoryId", file);
            BigDecimal limit = StorageJson.decimal(budget, "limit", file);
            if (!budgetedCategories.add(categoryId)) {
                throw StorageJson.domainViolation(file, "duplicate budget at budgets[" + index + "]");
            }
            try {
                wallet.setBudget(categoryId, limit);
            } catch (IllegalArgumentException error) {
                throw StorageJson.domainViolation(file, "invalid budget or category link at budgets[" + index + "]");
            }
        }
    }

    private static TransactionType type(JsonNode object, Path file) {
        String type = StorageJson.text(object, "type", file);
        try {
            return TransactionType.valueOf(type);
        } catch (IllegalArgumentException error) {
            throw StorageJson.invalid(file, "unknown transaction type");
        }
    }

    private static LocalDateTime dateTime(JsonNode transaction, Path file) {
        String date = StorageJson.text(transaction, "createdAt", file);
        try {
            return LocalDateTime.parse(date);
        } catch (DateTimeParseException error) {
            throw StorageJson.invalid(file, "createdAt must be an ISO-8601 local date-time");
        }
    }
}

package io.github.gratefultolord.finance.infrastructure.storage;

import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.gratefultolord.finance.core.model.Wallet;

/** Uses the same strict JSON rules and wallet payload as permanent storage. */
public final class JsonWalletExchange {
    public static final int MAX_FILE_BYTES = StorageJson.MAX_DOCUMENT_BYTES;
    private static final String FORMAT = "pf-manager-wallet";

    private JsonWalletExchange() {
    }

    public static Optional<Wallet> read(Path file) {
        return StorageJson.readDocument(file).map(document -> {
            StorageJson.requireFields(document, file, "schemaVersion", "format", "walletId",
                    "categories", "transactions", "budgets");
            if (!FORMAT.equals(StorageJson.text(document, "format", file))) {
                throw StorageJson.invalid(file, "expected format pf-manager-wallet");
            }
            UUID id = StorageJson.uuid(document, "walletId", file);
            ObjectNode wallet = (ObjectNode) document;
            wallet.remove("format");
            wallet.set("id", wallet.remove("walletId"));
            return JsonWalletStorage.restoreWallet(wallet, file, id);
        });
    }

    public static byte[] encode(Path file, Wallet wallet) {
        ObjectNode stored = JsonWalletStorage.toDocument(wallet, file);
        ObjectNode exchange = StorageJson.newDocument().put("format", FORMAT);
        exchange.set("walletId", stored.get("id"));
        exchange.set("categories", stored.get("categories"));
        exchange.set("transactions", stored.get("transactions"));
        exchange.set("budgets", stored.get("budgets"));
        return StorageJson.encodeDocument(file, exchange);
    }

    public static void validateStorable(Path source, Wallet wallet) {
        StorageJson.encodeDocument(source, JsonWalletStorage.toDocument(wallet, source));
    }
}

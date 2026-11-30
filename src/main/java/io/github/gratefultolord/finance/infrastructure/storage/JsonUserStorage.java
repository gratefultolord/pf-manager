package io.github.gratefultolord.finance.infrastructure.storage;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.gratefultolord.finance.core.model.UserAccount;
import io.github.gratefultolord.finance.core.repository.UserStorage;

/** UTF-8 account storage. JSON is unencrypted and depends on operating-system access controls. */
public final class JsonUserStorage implements UserStorage {
    private final Path file;

    public JsonUserStorage(Path file) {
        this.file = Objects.requireNonNull(file, "file must not be null");
    }

    @Override
    public void saveAll(List<UserAccount> accounts) {
        List<UserAccount> snapshot = List.copyOf(accounts);
        validateUniqueness(snapshot);

        ObjectNode document = StorageJson.newDocument();
        ArrayNode users = document.putArray("users");
        for (UserAccount account : snapshot) {
            users.addObject()
                    .put("id", account.id().toString())
                    .put("username", account.username())
                    .put("passwordHash", account.passwordHash())
                    .put("walletId", account.walletId().toString());
        }
        StorageJson.writeDocument(file, document);
    }

    @Override
    public List<UserAccount> loadAll() {
        return StorageJson.readDocument(file).map(this::readAccounts).orElseGet(List::of);
    }

    List<UserAccount> loadRequired() {
        return StorageJson.readDocument(file).map(this::readAccounts)
                .orElseThrow(() -> StorageJson.invalid(file, "required account file is missing"));
    }

    private List<UserAccount> readAccounts(JsonNode document) {
        StorageJson.requireFields(document, file, "schemaVersion", "users");
        List<UserAccount> accounts = new ArrayList<>();
        for (JsonNode user : StorageJson.array(document, "users", file)) {
            StorageJson.requireFields(user, file, "id", "username", "passwordHash", "walletId");
            UUID id = StorageJson.uuid(user, "id", file);
            String username = StorageJson.text(user, "username", file);
            String hash = StorageJson.text(user, "passwordHash", file);
            UUID walletId = StorageJson.uuid(user, "walletId", file);
            try {
                accounts.add(new UserAccount(id, username, hash, walletId));
            } catch (IllegalArgumentException error) {
                throw StorageJson.domainViolation(file, "invalid username or blank password hash at users[" + accounts.size() + "]");
            }
        }
        try {
            validateUniqueness(accounts);
        } catch (IllegalArgumentException error) {
            throw StorageJson.domainViolation(file, error.getMessage());
        }
        return List.copyOf(accounts);
    }

    static void validateUniqueness(List<UserAccount> accounts) {
        Set<UUID> userIds = new HashSet<>();
        Set<String> usernames = new HashSet<>();
        Set<UUID> walletIds = new HashSet<>();
        for (UserAccount account : accounts) {
            if (!userIds.add(account.id())) {
                throw new IllegalArgumentException("duplicate user ID");
            }
            if (!usernames.add(account.username())) {
                throw new IllegalArgumentException("duplicate normalized username");
            }
            if (!walletIds.add(account.walletId())) {
                throw new IllegalArgumentException("duplicate wallet ID");
            }
        }
    }
}

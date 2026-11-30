package io.github.gratefultolord.finance.core.repository;

import java.util.List;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.UserAccount;

/** Saves and restores user accounts independently of their wallet state. */
public interface UserStorage {
    /**
     * Replaces all saved accounts with the supplied list. An empty list clears the saved accounts.
     *
     * @param accounts the complete list of accounts to save
     * @throws NullPointerException if {@code accounts} or any of its elements is null
     * @throws IllegalArgumentException if the list contains duplicate user IDs, normalized usernames,
     *         or wallet IDs
     * @throws StorageException if the accounts cannot be saved
     */
    void saveAll(List<UserAccount> accounts);

    /**
     * Restores all saved accounts.
     *
     * @return the saved accounts, or an empty list if no accounts have been saved or the saved list is empty
     * @throws StorageException if the saved data cannot be read or is corrupted or invalid,
     *         including duplicate user IDs, normalized usernames, or wallet IDs
     */
    List<UserAccount> loadAll();
}

package io.github.gratefultolord.finance.core.repository;

import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Wallet;

/** Saves and restores wallet state by wallet ID. */
public interface WalletStorage {
    /**
     * Saves the current state of a wallet, replacing any state previously saved for the same ID.
     *
     * @param wallet the wallet to save
     * @throws NullPointerException if {@code wallet} is null
     * @throws StorageException if the wallet state cannot be saved
     */
    void save(Wallet wallet);

    /**
     * Restores the saved state of a wallet by ID.
     *
     * @param walletId the ID of the wallet to restore
     * @return the restored wallet, or an empty {@code Optional} if no saved state exists for this ID
     * @throws NullPointerException if {@code walletId} is null
     * @throws StorageException if the saved state cannot be read or is corrupted or invalid
     */
    Optional<Wallet> load(UUID walletId);
}

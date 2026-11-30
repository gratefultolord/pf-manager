package io.github.gratefultolord.finance.application.port;

import io.github.gratefultolord.finance.core.exception.StorageException;
import io.github.gratefultolord.finance.core.model.Wallet;

/** Checks whether a wallet can be serialized for permanent storage without modifying it or writing files. */
@FunctionalInterface
public interface WalletStorageValidator {
    /** @throws StorageException if the wallet cannot be represented in the storage format */
    void validate(Wallet wallet);
}

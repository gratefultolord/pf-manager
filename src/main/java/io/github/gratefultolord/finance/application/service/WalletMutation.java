package io.github.gratefultolord.finance.application.service;

import java.util.Objects;
import java.util.function.Function;

import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
import io.github.gratefultolord.finance.core.model.Wallet;

/** Preflights persistent commands before changing the live wallet. */
final class WalletMutation {
    static final WalletMutation IN_MEMORY = new WalletMutation(wallet -> { });

    private final WalletStorageValidator validator;

    WalletMutation(WalletStorageValidator validator) {
        this.validator = Objects.requireNonNull(validator, "validator must not be null");
    }

    <T> T apply(Wallet wallet, Function<Wallet, T> operation) {
        if (this == IN_MEMORY) {
            return operation.apply(wallet);
        }
        Wallet candidate = new Wallet(wallet.getId());
        candidate.replaceContentsFrom(wallet);
        T result = operation.apply(candidate);
        validator.validate(candidate);
        wallet.replaceContentsFrom(candidate);
        return result;
    }
}

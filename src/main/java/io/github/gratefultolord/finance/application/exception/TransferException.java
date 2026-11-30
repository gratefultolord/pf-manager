package io.github.gratefultolord.finance.application.exception;

import java.util.Objects;

/** An expected rejection of a transfer before either live wallet has changed. */
public final class TransferException extends RuntimeException {
    public enum Reason {
        RECIPIENT_NOT_FOUND, INVALID_USERNAME, SELF_TRANSFER, INVALID_AMOUNT, INSUFFICIENT_FUNDS, STORAGE_LIMIT
    }

    private final Reason reason;

    public TransferException(Reason reason) {
        super(Objects.requireNonNull(reason).name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

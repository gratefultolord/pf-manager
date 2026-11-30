package io.github.gratefultolord.finance.core.exception;

/** Indicates a failure while saving or loading application data. */
public final class StorageException extends RuntimeException {
    /**
     * Creates a storage exception with a detail message.
     *
     * @param message a description of the failure
     */
    public StorageException(String message) {
        super(message);
    }

    /**
     * Creates a storage exception with a detail message and the original cause.
     *
     * @param message a description of the failure
     * @param cause the underlying failure
     */
    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}

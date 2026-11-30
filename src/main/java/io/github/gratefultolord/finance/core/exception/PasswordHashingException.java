package io.github.gratefultolord.finance.core.exception;

/** Indicates a cryptographic failure while hashing or verifying a password. */
public final class PasswordHashingException extends RuntimeException {
    /**
     * Creates a password hashing exception with a detail message.
     *
     * @param message a description of the failure
     */
    public PasswordHashingException(String message) {
        super(message);
    }

    /**
     * Creates a password hashing exception with a detail message and the original cause.
     *
     * @param message a description of the failure
     * @param cause the underlying failure
     */
    public PasswordHashingException(String message, Throwable cause) {
        super(message, cause);
    }
}

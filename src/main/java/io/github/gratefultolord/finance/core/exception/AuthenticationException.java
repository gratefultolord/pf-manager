package io.github.gratefultolord.finance.core.exception;

/** Indicates that the supplied credentials could not be authenticated. */
public final class AuthenticationException extends RuntimeException {
    public AuthenticationException(String message) {
        super(message);
    }
}

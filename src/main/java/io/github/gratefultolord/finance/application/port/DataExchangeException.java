package io.github.gratefultolord.finance.application.port;

/** A user file could not be read, validated or written. */
public final class DataExchangeException extends RuntimeException {
    public DataExchangeException(String message) {
        super(message);
    }
}

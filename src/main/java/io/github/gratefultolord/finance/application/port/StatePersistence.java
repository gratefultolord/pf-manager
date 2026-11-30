package io.github.gratefultolord.finance.application.port;

/** Commits application state after a successful user command and before it is acknowledged. */
@FunctionalInterface
public interface StatePersistence {
    StatePersistence NONE = () -> { };

    void save();
}

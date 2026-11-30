package io.github.gratefultolord.finance.core.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.gratefultolord.finance.core.model.User;

/** Stores registered users and provides lookup by identifier or username. */
public interface UserRepository {
    /**
     * Registers a new user and associates the user's wallet with that account.
     *
     * @param user the user to register
     * @throws NullPointerException if {@code user} is null
     * @throws IllegalArgumentException if the user ID or case-insensitive username is already registered,
     *         or if the wallet ID already belongs to another user
     */
    void save(User user);

    /**
     * Finds a registered user by ID.
     *
     * @param id the user ID to look up
     * @return the user if found, otherwise an empty {@code Optional}
     * @throws NullPointerException if {@code id} is null
     */
    Optional<User> findById(UUID id);

    /**
     * Finds a registered user by username, ignoring case.
     * Uses the validation and normalization rules of {@link User#normalizeUsername(String)}.
     *
     * @param username the username to look up
     * @return the user if a username matches, otherwise an empty {@code Optional}
     * @throws NullPointerException if {@code username} is null
     * @throws IllegalArgumentException if the username has an invalid format
     */
    Optional<User> findByUsername(String username);

    /**
     * Returns an unmodifiable snapshot of registered users, sorted by normalized username.
     * The users and their wallets remain the same instances held by the repository.
     */
    List<User> findAll();

    /**
     * Checks whether a username is registered, ignoring case.
     *
     * @param username the username to look up
     * @return {@code true} if a username matches, otherwise {@code false}
     * @throws NullPointerException if {@code username} is null
     * @throws IllegalArgumentException if the username has an invalid format
     */
    default boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }
}

package io.github.gratefultolord.finance.core.model;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public final class User {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("[a-zA-Z0-9_]{3,20}");

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final Wallet wallet;

    public User(UUID id, String username, String passwordHash, Wallet wallet) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = normalizeUsername(username);
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        if (this.passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        this.wallet = Objects.requireNonNull(wallet, "wallet must not be null");
    }

    public static User create(String username, String passwordHash) {
        return new User(UUID.randomUUID(), username, passwordHash, Wallet.create());
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Wallet getWallet() {
        return wallet;
    }

    /**
     * Validates a username and converts it to lowercase using {@link Locale#ROOT}.
     *
     * @param username the username to normalize
     * @return the lowercase username
     * @throws NullPointerException if {@code username} is null
     * @throws IllegalArgumentException if the username has an invalid format
     */
    public static String normalizeUsername(String username) {
        Objects.requireNonNull(username, "username must not be null");
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new IllegalArgumentException("username must contain 3 to 20 ASCII letters, digits, or underscores");
        }
        return username.toLowerCase(Locale.ROOT);
    }
}

package io.github.gratefultolord.finance.core.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Account data stored independently of the wallet state.
 *
 * @param id the user ID
 * @param username the username, stored in normalized form
 * @param passwordHash the stored password hash
 * @param walletId the ID of the associated wallet
 */
public record UserAccount(UUID id, String username, String passwordHash, UUID walletId) {
    /**
     * Creates an account and normalizes its username.
     *
     * @param id the user ID
     * @param username the username to normalize
     * @param passwordHash the password hash to preserve
     * @param walletId the ID of the associated wallet
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if the username has an invalid format or the hash is blank
     */
    public UserAccount {
        Objects.requireNonNull(id, "id must not be null");
        username = User.normalizeUsername(username);
        Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        if (passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        Objects.requireNonNull(walletId, "walletId must not be null");
    }

    /**
     * Extracts account data from a user.
     *
     * @param user the source user
     * @return the account with the user's wallet ID
     * @throws NullPointerException if {@code user} is null
     */
    public static UserAccount fromUser(User user) {
        Objects.requireNonNull(user, "user must not be null");
        return new UserAccount(user.getId(), user.getUsername(), user.getPasswordHash(), user.getWallet().getId());
    }

    @Override
    public String toString() {
        return "UserAccount[id=" + id + ", username=" + username + ", walletId=" + walletId + "]";
    }
}

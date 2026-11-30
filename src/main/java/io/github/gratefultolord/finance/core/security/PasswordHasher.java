package io.github.gratefultolord.finance.core.security;

import io.github.gratefultolord.finance.core.exception.PasswordHashingException;

/** Creates and verifies salted password hashes. */
public interface PasswordHasher {
    /**
     * Hashes a password with a fresh random salt. The supplied array remains unchanged,
     * and the caller is responsible for clearing it after use.
     *
     * @param password the password to hash
     * @return an encoded hash containing the algorithm identifier, parameters, salt, and derived hash
     * @throws NullPointerException if {@code password} is null
     * @throws PasswordHashingException if the cryptographic operation cannot be completed
     */
    String hash(char[] password);

    /**
     * Checks a password against an encoded hash. The supplied array remains unchanged,
     * and the caller is responsible for clearing it after use.
     *
     * @param password the password to check
     * @param encodedHash the stored hash and its verification parameters
     * @return {@code true} if the password matches, or {@code false} if it differs
     * @throws NullPointerException if {@code password} or {@code encodedHash} is null
     * @throws IllegalArgumentException if {@code encodedHash} has an invalid format
     * @throws PasswordHashingException if the cryptographic operation cannot be completed
     */
    boolean verify(char[] password, String encodedHash);
}

package io.github.gratefultolord.finance.infrastructure.security;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import io.github.gratefultolord.finance.core.exception.PasswordHashingException;
import io.github.gratefultolord.finance.core.security.PasswordHasher;

public final class Pbkdf2PasswordHasher implements PasswordHasher {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String ALGORITHM_ID = "pbkdf2-sha256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int MAX_ITERATIONS = 2_000_000;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String hash(char[] password) {
        Objects.requireNonNull(password, "password must not be null");
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        secureRandom.nextBytes(salt);

        byte[] derivedKey = deriveKey(password, salt, ITERATIONS);
        try {
            Base64.Encoder encoder = Base64.getEncoder();
            return ALGORITHM_ID + "$" + ITERATIONS + "$" + encoder.encodeToString(salt)
                    + "$" + encoder.encodeToString(derivedKey);
        } finally {
            Arrays.fill(derivedKey, (byte) 0);
        }
    }

    @Override
    public boolean verify(char[] password, String encodedHash) {
        Objects.requireNonNull(password, "password must not be null");
        Encoding encoding = decodeEncoding(encodedHash);
        try {
            byte[] actualKey = deriveKey(password, encoding.salt(), encoding.iterations());
            try {
                return MessageDigest.isEqual(encoding.key(), actualKey);
            } finally {
                Arrays.fill(actualKey, (byte) 0);
            }
        } finally {
            Arrays.fill(encoding.key(), (byte) 0);
        }
    }

    /** Validates stored credentials without deriving a password or exposing the encoded value. */
    public static void validateEncoding(String encodedHash) {
        Arrays.fill(decodeEncoding(encodedHash).key(), (byte) 0);
    }

    private static Encoding decodeEncoding(String encodedHash) {
        Objects.requireNonNull(encodedHash, "encodedHash must not be null");
        String[] parts = encodedHash.split("\\$", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("encoded hash must have four components");
        }
        if (!ALGORITHM_ID.equals(parts[0])) {
            throw new IllegalArgumentException("unsupported password hashing algorithm");
        }

        int iterations = parseIterations(parts[1]);
        byte[] salt = decodeComponent(parts[2], SALT_LENGTH_BYTES, "salt");
        byte[] key = decodeComponent(parts[3], KEY_LENGTH_BITS / Byte.SIZE, "derived key");
        return new Encoding(iterations, salt, key);
    }

    private record Encoding(int iterations, byte[] salt, byte[] key) { }

    private static int parseIterations(String value) {
        int iterations;
        try {
            iterations = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("password hash iteration count must be an integer");
        }
        if (iterations < 1 || iterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException("password hash iteration count is out of range");
        }
        return iterations;
    }

    private static byte[] decodeComponent(String value, int expectedLength, String name) {
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("password hash " + name + " must be valid Base64");
        }
        if (decoded.length != expectedLength) {
            Arrays.fill(decoded, (byte) 0);
            throw new IllegalArgumentException("password hash " + name + " has an invalid length");
        }
        return decoded;
    }

    private static byte[] deriveKey(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new PasswordHashingException("could not derive a password hash", exception);
        } finally {
            spec.clearPassword();
        }
    }
}

package io.github.gratefultolord.finance.infrastructure.security;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.gratefultolord.finance.core.security.PasswordHasher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Pbkdf2PasswordHasherTest {
    private static final String PASSWORD = "ExamplePassword123";
    private static final String ALGORITHM_ID = "pbkdf2-sha256";
    private static final String SALT = base64(new byte[16]);
    private static final String KEY = base64(new byte[32]);
    private static final String WELL_FORMED_HASH = ALGORITHM_ID + "$1$" + SALT + "$" + KEY;

    private final PasswordHasher hasher = new Pbkdf2PasswordHasher();

    @Test
    void shouldHashPasswordUsingExpectedFormat() {
        String encodedHash = hasher.hash(PASSWORD.toCharArray());

        String[] parts = encodedHash.split("\\$", -1);
        assertEquals(4, parts.length);
        assertEquals(ALGORITHM_ID, parts[0]);
        assertEquals("600000", parts[1]);
        assertEquals(16, Base64.getDecoder().decode(parts[2]).length);
        assertEquals(32, Base64.getDecoder().decode(parts[3]).length);
    }

    @Test
    void shouldVerifyCorrectPasswordAndRejectIncorrectPassword() {
        String encodedHash = hasher.hash(PASSWORD.toCharArray());

        assertTrue(hasher.verify(PASSWORD.toCharArray(), encodedHash));
        assertFalse(hasher.verify("ExamplePassword124".toCharArray(), encodedHash));
    }

    @Test
    void shouldUseDifferentSaltsForSamePasswordAndVerifyBothHashes() {
        char[] password = PASSWORD.toCharArray();

        String first = hasher.hash(password);
        String second = hasher.hash(password);

        assertNotEquals(first, second);
        assertNotEquals(first.split("\\$", -1)[2], second.split("\\$", -1)[2]);
        assertTrue(hasher.verify(password, first));
        assertTrue(hasher.verify(password, second));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Пароль🔐漢字", ""})
    void shouldSupportUnicodeAndEmptyPasswords(String value) {
        String encodedHash = hasher.hash(value.toCharArray());

        assertTrue(hasher.verify(value.toCharArray(), encodedHash));
        assertFalse(hasher.verify((value + "x").toCharArray(), encodedHash));
    }

    @Test
    void shouldRejectNullPasswordWhenHashing() {
        assertThrows(NullPointerException.class, () -> hasher.hash(null));
    }

    @Test
    void shouldRejectNullPasswordWhenVerifying() {
        assertThrows(NullPointerException.class, () -> hasher.verify(null, WELL_FORMED_HASH));
    }

    @Test
    void shouldRejectNullEncodedHash() {
        assertThrows(NullPointerException.class, () -> hasher.verify(PASSWORD.toCharArray(), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ALGORITHM_ID, ALGORITHM_ID + "$1$unused"})
    void shouldRejectMissingComponents(String encodedHash) {
        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void shouldRejectExtraComponentEvenIfEmpty() {
        assertThrows(IllegalArgumentException.class,
                () -> hasher.verify(PASSWORD.toCharArray(), WELL_FORMED_HASH + "$"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "pbkdf2-sha512"})
    void shouldRejectUnsupportedAlgorithm(String algorithm) {
        String encodedHash = algorithm + "$1$" + SALT + "$" + KEY;

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-number", "1.5", "0", "-1", "2000001", "2147483648"})
    void shouldRejectInvalidIterationCount(String iterations) {
        String encodedHash = ALGORITHM_ID + "$" + iterations + "$" + SALT + "$" + KEY;

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void shouldRejectInvalidBase64Salt() {
        String encodedHash = ALGORITHM_ID + "$1$%%%$" + KEY;

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void shouldRejectInvalidBase64Key() {
        String encodedHash = ALGORITHM_ID + "$1$" + SALT + "$%%%";

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 15, 17})
    void shouldRejectIncorrectSaltLength(int saltLength) {
        String encodedHash = ALGORITHM_ID + "$1$" + base64(new byte[saltLength]) + "$" + KEY;

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 31, 33})
    void shouldRejectIncorrectKeyLength(int keyLength) {
        String encodedHash = ALGORITHM_ID + "$1$" + SALT + "$" + base64(new byte[keyLength]);

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(PASSWORD.toCharArray(), encodedHash));
    }

    @Test
    void shouldNotModifyPasswordWhenHashing() {
        char[] password = PASSWORD.toCharArray();
        char[] original = password.clone();

        hasher.hash(password);

        assertArrayEquals(original, password);
    }

    @Test
    void shouldNotModifyPasswordWhenVerifying() {
        char[] password = PASSWORD.toCharArray();
        char[] original = password.clone();
        String encodedHash = hasher.hash(original.clone());

        assertTrue(hasher.verify(password, encodedHash));

        assertArrayEquals(original, password);
    }

    @Test
    void shouldNotModifyPasswordOrExposeSecretsWhenVerificationFails() {
        char[] password = PASSWORD.toCharArray();
        char[] original = password.clone();
        String invalidHash = ALGORITHM_ID + "$sensitive-invalid-count$" + SALT + "$" + KEY;

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> hasher.verify(password, invalidHash));

        assertArrayEquals(original, password);
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String message = String.valueOf(cause.getMessage());
            assertFalse(message.contains(PASSWORD));
            assertFalse(message.contains("sensitive-invalid-count"));
            assertFalse(message.contains(KEY));
        }
    }

    @Test
    void shouldVerifyKnownWycheproofVectorUsingStoredIterationCount() {
        // C2SP Wycheproof pbkdf2_hmacsha256_test.json, tcId 32. PBKDF2's first 32 bytes
        // are the same when requesting 32 bytes or the full 65 bytes in the source vector.
        HexFormat hex = HexFormat.of();
        char[] password = new String(hex.parseHex("da8ddcacde86d3b0"), StandardCharsets.UTF_8).toCharArray();
        String salt = base64(hex.parseHex("f3eb3938f338fe8639813beacd8100a5"));
        String key = base64(hex.parseHex("4438d49f0cd0ff7026fa6283b25bac570e1c845eaccdd80060e896f5420ee545"));

        assertTrue(hasher.verify(password, ALGORITHM_ID + "$4096$" + salt + "$" + key));
        assertFalse(hasher.verify(password, ALGORITHM_ID + "$4097$" + salt + "$" + key));
    }

    private static String base64(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }
}

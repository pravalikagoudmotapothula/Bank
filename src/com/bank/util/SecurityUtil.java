package com.bank.util;

import com.bank.exception.BankingException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Security helpers for PIN validation, salted PBKDF2 hashing, and constant-time comparison.
 */
public final class SecurityUtil {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern PIN_PATTERN = Pattern.compile("\\d{4,6}");
    private static final int SALT_BYTES = 16;
    private static final int PBKDF2_ITERATIONS = 10_000;
    private static final int KEY_LENGTH_BITS = 256;

    private SecurityUtil() {
    }

    public static void validatePinFormat(String pin) {
        if (pin == null || !PIN_PATTERN.matcher(pin).matches()) {
            throw new BankingException("PIN must be 4 to 6 numeric digits.");
        }
    }

    public static String generateSalt() {
        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashPin(String pin, String base64Salt) {
        if (pin == null || base64Salt == null) {
            throw new BankingException("PIN and salt must not be null.");
        }
        try {
            byte[] salt = Base64.getDecoder().decode(base64Salt);
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = factory.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | IllegalArgumentException ex) {
            throw new BankingException("Failed to hash PIN securely.", ex);
        }
    }

    public static boolean verifyPin(String candidatePin, String base64Salt, String expectedBase64Hash) {
        if (candidatePin == null || base64Salt == null || expectedBase64Hash == null) {
            return false;
        }
        String candidateHash = hashPin(candidatePin, base64Salt);
        byte[] candidateBytes = Base64.getDecoder().decode(candidateHash);
        byte[] expectedBytes = Base64.getDecoder().decode(expectedBase64Hash);
        return MessageDigest.isEqual(candidateBytes, expectedBytes);
    }
}

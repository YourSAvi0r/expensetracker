package com.expensetracker.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Component;

/**
 * Checks passwords that were hashed by the OLD browser-only website (password_algo = 'pbkdf2-sha256' or
 * 'sha256'), for example the demo user from expense_tracker_demo_data.sql. After such a user logs in
 * successfully, AuthService replaces the old hash with BCrypt, so legacy hashes disappear over time.
 * NEW passwords are never hashed this way.
 */
@Component
public class LegacyPasswordVerifier {

    /** Same settings as the website's hash2(): PBKDF2-HMAC-SHA256, 150000 rounds, 256-bit output. */
    private static final int PBKDF2_ROUNDS = 150_000;
    private static final int PBKDF2_BITS = 256;

    public boolean matches(String algorithm, String salt, String storedHash, String rawPassword) {
        if (salt == null || storedHash == null || algorithm == null) {
            return false;
        }
        String calculated = switch (algorithm) {
            case "pbkdf2-sha256" -> pbkdf2Hex(rawPassword, salt);
            case "sha256" -> sha256Hex(salt + rawPassword);
            default -> null;                       // unknown algorithm: never matches
        };
        if (calculated == null) {
            return false;
        }
        // MessageDigest.isEqual compares in constant time, so timing cannot reveal how many characters matched.
        return MessageDigest.isEqual(
                calculated.getBytes(StandardCharsets.UTF_8),
                storedHash.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    private String pbkdf2Hex(String password, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt.getBytes(StandardCharsets.UTF_8),
                    PBKDF2_ROUNDS, PBKDF2_BITS);
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(key);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("PBKDF2 is not available in this JVM", ex);
        }
    }

    private String sha256Hex(String text) {
        return TokenUtil.sha256Hex(text);
    }
}

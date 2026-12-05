package com.expensetracker.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** Small helpers for session tokens. The browser gets the token; MySQL stores only its SHA-256. */
public final class TokenUtil {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TokenUtil() {
    }

    /** 32 random bytes (256 bits) as 43 URL-safe characters. Impossible to guess. */
    public static String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Reset-code letters: no 0/O and no 1/I, so a code read from an e-mail cannot be mistyped. 32 symbols. */
    public static final String RESET_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int RESET_CODE_LENGTH = 8;

    /** A short one-time reset code such as K7M2Q9XP (8 x 5 bits = 40 bits; shown to users as K7M2-Q9XP). */
    public static String generateResetCode() {
        StringBuilder code = new StringBuilder(RESET_CODE_LENGTH);
        for (int i = 0; i < RESET_CODE_LENGTH; i++) {
            code.append(RESET_ALPHABET.charAt(RANDOM.nextInt(RESET_ALPHABET.length())));
        }
        return code.toString();
    }

    /**
     * What the user typed ("k7m2-q9xp", " K7M2 Q9XP ") as the stored form ("K7M2Q9XP"), or null when it can
     * never be a valid code (wrong length, or a character such as 0, O, 1 or I that codes never contain).
     */
    public static String normalizeResetCode(String typed) {
        if (typed == null) {
            return null;
        }
        StringBuilder code = new StringBuilder(RESET_CODE_LENGTH);
        for (int i = 0; i < typed.length(); i++) {
            char c = Character.toUpperCase(typed.charAt(i));
            if (c == '-' || c == ' ') {
                continue;
            }
            if (RESET_ALPHABET.indexOf(c) < 0 || code.length() == RESET_CODE_LENGTH) {
                return null;
            }
            code.append(c);
        }
        return code.length() == RESET_CODE_LENGTH ? code.toString() : null;
    }

    /** Constant-time comparison of two hex hashes, so response time does not leak how many characters match. */
    public static boolean sameHash(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    /** SHA-256 as 64 lower-case hex characters: exactly what fits the CHAR(64) token_hash column. */
    public static String sha256Hex(String text) {
        return sha256Hex(text.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", ex);
        }
    }
}

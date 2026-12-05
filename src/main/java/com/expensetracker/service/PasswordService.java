package com.expensetracker.service;

import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.security.LegacyPasswordVerifier;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Everything about passwords in one place: hashing new ones, checking old and new ones. */
@Service
public class PasswordService {

    /** The value stored in users.password_algo for every password this server hashes. */
    public static final String BCRYPT = "bcrypt";

    /** BCrypt only reads the first 72 BYTES of a password, so longer ones are refused instead of silently cut. */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final PasswordEncoder encoder;
    private final LegacyPasswordVerifier legacyVerifier;
    private final String dummyHash;

    public PasswordService(PasswordEncoder encoder, LegacyPasswordVerifier legacyVerifier) {
        this.encoder = encoder;
        this.legacyVerifier = legacyVerifier;
        // A real BCrypt hash of a throw-away text. Used only to spend the same time when a login names an
        // account that does not exist (see burnTime).
        this.dummyHash = encoder.encode("this-is-not-a-real-password");
    }

    /** BCrypt hash with its own random salt inside; store it in users.password_hash. */
    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    /** True if rawPassword is the password of this user (BCrypt, or an old browser-made hash). */
    public boolean matches(User user, String rawPassword) {
        if (BCRYPT.equals(user.getPasswordAlgo())) {
            return encoder.matches(rawPassword, user.getPasswordHash());
        }
        return legacyVerifier.matches(user.getPasswordAlgo(), user.getPasswordSalt(),
                user.getPasswordHash(), rawPassword);
    }

    /** Old-style hash that should be replaced by BCrypt after a successful login. */
    public boolean needsUpgrade(User user) {
        return !BCRYPT.equals(user.getPasswordAlgo());
    }

    /**
     * Do the same slow work as a real check. Without this, "unknown account" would answer faster than
     * "wrong password" and an attacker could use the difference to discover which accounts exist.
     */
    public void burnTime(String rawPassword) {
        encoder.matches(rawPassword, dummyHash);
    }

    /** Refuse passwords that BCrypt would silently shorten. */
    public void checkMaxLength(String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please correct the highlighted fields.",
                    Map.of("password", "Password is too long (maximum 72 bytes)."));
        }
    }
}

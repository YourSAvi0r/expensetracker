package com.expensetracker.config;

import jakarta.annotation.PostConstruct;
import java.util.Locale;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Login settings. Spring fills these fields from the "app.auth.*" lines of application.properties
 * (which in turn read COOKIE_SECURE, SESSION_HOURS ... from your .env). The values below are the defaults.
 */
@Component
@ConfigurationProperties(prefix = "app.auth")
@Getter
@Setter
public class AuthProperties {

    private String cookieName = "ET_SESSION";
    private boolean cookieSecure = false;
    private String cookieSameSite = "Lax";
    private int sessionHours = 12;
    private int rememberDays = 30;
    private int maxFailedAttempts = 5;
    private int lockMinutes = 5;
    private int bcryptStrength = 12;

    /** Stops the application at startup (with a clear message) instead of failing later in a confusing way. */
    @PostConstruct
    void validate() {
        String sameSite = cookieSameSite == null ? "" : cookieSameSite.trim().toLowerCase(Locale.ROOT);
        switch (sameSite) {
            case "lax" -> cookieSameSite = "Lax";
            case "strict" -> cookieSameSite = "Strict";
            case "none" -> cookieSameSite = "None";
            default -> throw new IllegalStateException("COOKIE_SAME_SITE must be Lax, Strict or None");
        }
        if ("None".equals(cookieSameSite) && !cookieSecure) {
            throw new IllegalStateException(
                    "COOKIE_SAME_SITE=None only works together with COOKIE_SECURE=true (HTTPS)");
        }
        if (bcryptStrength < 10 || bcryptStrength > 14) {
            throw new IllegalStateException("BCRYPT_STRENGTH must be between 10 and 14");
        }
        if (sessionHours < 1 || rememberDays < 1 || maxFailedAttempts < 1 || lockMinutes < 1) {
            throw new IllegalStateException("app.auth session/lock settings must be at least 1");
        }
    }
}

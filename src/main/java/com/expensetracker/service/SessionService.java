package com.expensetracker.service;

import com.expensetracker.config.AuthProperties;
import com.expensetracker.entity.User;
import com.expensetracker.entity.UserSession;
import com.expensetracker.repository.UserSessionRepository;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.security.TokenUtil;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates, finds and removes login sessions (table user_sessions).
 * The browser holds a random token; MySQL holds only the token's SHA-256 hash. Even someone who could
 * read the whole database could not log in as a user with it.
 */
@Service
public class SessionService {

    /** The token to give to the browser, plus how long the cookie should live (null = until the browser closes). */
    public record IssuedSession(String token, Duration cookieMaxAge) {
    }

    /** last_used_at is refreshed at most this often, so reading data does not cause a database write every time. */
    private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

    /** Real tokens are 43 characters; anything much longer is junk and is not even hashed. */
    private static final int MAX_TOKEN_LENGTH = 128;

    private final UserSessionRepository sessions;
    private final AuthProperties props;

    public SessionService(UserSessionRepository sessions, AuthProperties props) {
        this.sessions = sessions;
        this.props = props;
    }

    @Transactional
    public IssuedSession create(User user, boolean rememberMe, String ipAddress, String userAgent) {
        Duration lifetime = rememberMe ? Duration.ofDays(props.getRememberDays())
                                       : Duration.ofHours(props.getSessionHours());
        String token = TokenUtil.generateToken();

        UserSession session = new UserSession();
        session.setUser(user);
        session.setTokenHash(TokenUtil.sha256Hex(token));
        session.setRememberMe(rememberMe);
        session.setIpAddress(cut(ipAddress, 45));
        session.setUserAgent(cut(userAgent, 255));
        session.setExpiresAt(utcNow().plus(lifetime));
        sessions.save(session);

        // "Remember me" = a cookie that survives closing the browser. Otherwise a cookie the browser forgets.
        return new IssuedSession(token, rememberMe ? lifetime : null);
    }

    /** Who owns this token? Empty when the token is unknown or expired. Called on every request. */
    @Transactional
    public Optional<AuthenticatedUser> authenticate(String token) {
        if (token == null || token.isEmpty() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        LocalDateTime now = utcNow();
        return sessions.findValid(TokenUtil.sha256Hex(token), now).map(session -> {
            if (session.getLastUsedAt() == null || session.getLastUsedAt().isBefore(now.minus(TOUCH_INTERVAL))) {
                sessions.touch(session.getSessionId(), now);
            }
            // "Remember me" sessions (the desktop app uses them): once less than half of the lifetime is left,
            // start a fresh full lifetime. A session that is used regularly therefore never expires.
            if (Boolean.TRUE.equals(session.getRememberMe())
                    && session.getExpiresAt().isBefore(now.plus(Duration.ofDays(props.getRememberDays()).dividedBy(2)))) {
                sessions.extend(session.getSessionId(), now.plus(Duration.ofDays(props.getRememberDays())));
            }
            User user = session.getUser();
            return new AuthenticatedUser(user.getUserId(), user.getUsername(), user.getFullName(),
                    session.getSessionId());
        });
    }

    /** Logout: the token stops working immediately, everywhere. */
    @Transactional
    public void end(String token) {
        if (token != null && !token.isEmpty() && token.length() <= MAX_TOKEN_LENGTH) {
            sessions.deleteByTokenHash(TokenUtil.sha256Hex(token));
        }
    }

    @Transactional
    public int purgeExpired() {
        return sessions.deleteExpired(utcNow());
    }

    /** All Java-written times in this project are UTC (the connection also sets MySQL to UTC). */
    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static String cut(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}

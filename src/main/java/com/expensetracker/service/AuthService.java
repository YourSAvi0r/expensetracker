package com.expensetracker.service;

import com.expensetracker.config.AuthProperties;
import com.expensetracker.dto.AuthUserResponse;
import com.expensetracker.dto.LoginRequest;
import com.expensetracker.dto.RegisterRequest;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.User;
import com.expensetracker.entity.UserProfile;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.DefaultCategoryRepository;
import com.expensetracker.repository.UserProfileRepository;
import com.expensetracker.repository.UserRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration, login, logout and "who am I". All business rules of authentication live here; the
 * controller only passes data in and out.
 */
@Service
public class AuthService {

    /** What a successful register/login gives back: the user to show, and the session for the cookie. */
    public record AuthResult(AuthUserResponse user, SessionService.IssuedSession session) {
    }

    /** One message for "no such account" AND "wrong password": the reply must not reveal which one it was. */
    private static final String BAD_CREDENTIALS = "Wrong email, username or password.";

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final DefaultCategoryRepository defaultCategories;
    private final CategoryRepository categories;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AuthProperties props;

    public AuthService(UserRepository users, UserProfileRepository profiles,
                       DefaultCategoryRepository defaultCategories, CategoryRepository categories,
                       PasswordService passwords, SessionService sessions, AuthProperties props) {
        this.users = users;
        this.profiles = profiles;
        this.defaultCategories = defaultCategories;
        this.categories = categories;
        this.passwords = passwords;
        this.sessions = sessions;
        this.props = props;
    }

    /**
     * Creates the account, its profile row and the 7 default categories in ONE database transaction:
     * either everything is saved, or (if anything fails) nothing is. Then signs the new user in,
     * like the website does after sign-up.
     */
    @Transactional
    public AuthResult register(RegisterRequest request, String ipAddress, String userAgent) {
        String fullName = request.fullName().trim();
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        passwords.checkMaxLength(request.password());

        if (users.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "That username is taken. Try another.",
                    Map.of("username", "That username is taken. Try another."));
        }
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "That email is already registered.",
                    Map.of("email", "That email is already registered."));
        }

        User user = new User();
        user.setFullName(fullName);
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwords.hash(request.password()));
        user.setPasswordSalt(null);                          // BCrypt keeps its salt inside the hash
        user.setPasswordAlgo(PasswordService.BCRYPT);
        users.saveAndFlush(user);                            // flush now: gives the id and checks UNIQUE rules

        UserProfile profile = new UserProfile();             // all settings start at the schema defaults
        profile.setUser(user);
        profiles.save(profile);

        List<Category> starterCategories = defaultCategories.findAllByOrderByDefaultIdAsc().stream()
                .map(template -> {
                    Category category = new Category();
                    category.setUser(user);
                    category.setCategoryName(template.getCategoryName());
                    category.setType(template.getType());
                    category.setColor(template.getColor());
                    return category;
                })
                .toList();
        categories.saveAll(starterCategories);

        SessionService.IssuedSession session = sessions.create(user, false, ipAddress, userAgent);
        return new AuthResult(toResponse(user), session);
    }

    /**
     * Checks the password, enforces the lock-out rule and opens a session.
     * noRollbackFor is essential: when the password is wrong we throw an exception, but the "failed
     * attempts + 1" change must still be SAVED. Without it, the exception would undo the counter.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult login(LoginRequest request, String ipAddress, String userAgent) {
        String identifier = request.identifier().trim().toLowerCase(Locale.ROOT);
        String rawPassword = request.password();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        User user = findByIdentifier(identifier);
        if (user == null) {
            passwords.burnTime(rawPassword);                  // same slow work as a real check
            throw new ApiException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS);
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            long seconds = Duration.between(now, user.getLockedUntil()).toSeconds();
            long minutes = Math.max(1, (seconds + 59) / 60);  // round up
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed attempts. Try again in " + minutes + (minutes == 1 ? " minute." : " minutes."));
        }

        if (!passwords.matches(user, rawPassword)) {
            int failures = user.getFailedLoginCount() + 1;
            if (failures >= props.getMaxFailedAttempts()) {
                user.setLockedUntil(now.plusMinutes(props.getLockMinutes()));
                failures = 0;                                 // a fresh set of attempts after the lock ends
            }
            user.setFailedLoginCount(failures);
            throw new ApiException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS);
        }

        if (passwords.needsUpgrade(user)) {                   // old browser-made hash -> BCrypt, once
            user.setPasswordHash(passwords.hash(rawPassword));
            user.setPasswordSalt(null);
            user.setPasswordAlgo(PasswordService.BCRYPT);
        }
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);

        boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());
        SessionService.IssuedSession session = sessions.create(user, rememberMe, ipAddress, userAgent);
        return new AuthResult(toResponse(user), session);
    }

    /** Logout. Works (and does nothing) even if the token is unknown or already expired. */
    public void logout(String token) {
        sessions.end(token);
    }

    /** The account of an already authenticated user (the id comes from the session, never from the browser). */
    @Transactional(readOnly = true)
    public AuthUserResponse currentUser(Integer userId) {
        return users.findById(userId)
                .map(AuthService::toResponse)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));
    }

    /** Username or e-mail. If (very unlikely) both match different people, the username match wins. */
    private User findByIdentifier(String identifier) {
        List<User> matches = users.findByIdentifier(identifier);
        for (User candidate : matches) {
            if (candidate.getUsername().equalsIgnoreCase(identifier)) {
                return candidate;
            }
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    private static AuthUserResponse toResponse(User user) {
        return new AuthUserResponse(user.getFullName(), user.getUsername(), user.getEmail());
    }
}

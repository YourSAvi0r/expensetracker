package com.expensetracker.service;

import com.expensetracker.dto.PasswordResetRequest;
import com.expensetracker.dto.PasswordResetResponse;
import com.expensetracker.dto.ResetPasswordRequest;
import com.expensetracker.dto.VerifyResetCodeRequest;
import com.expensetracker.entity.PasswordReset;
import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.PasswordResetRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.repository.UserSessionRepository;
import com.expensetracker.security.TokenUtil;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Password reset with a short code sent by e-mail:
 *   1. POST /request  {email}               -> an 8-character code (e.g. K7M2-Q9XP) is e-mailed
 *   2. POST /verify   {email, token}        -> checks the code before the user picks a new password
 *   3. POST /confirm  {email, token, newPassword}
 *
 * Security rules:
 *  - only SHA-256(userId:code) is stored, so a database leak does not reveal usable codes;
 *  - a code works only together with the right e-mail, expires after 15 minutes and is single-use;
 *  - 5 wrong tries cancel the code (40-bit code + 5 tries = no realistic guessing);
 *  - a new code can be requested at most once a minute per account;
 *  - every reply to /request is the same, so nobody can find out which e-mails are registered.
 */
@Service
public class PasswordResetService {

    public static final int CODE_VALID_MINUTES = 15;
    static final int MAX_WRONG_TRIES = 5;
    static final Duration RESEND_WAIT = Duration.ofSeconds(60);

    private static final String GENERIC_MESSAGE =
            "If that email is registered, we have sent a reset code to it. Check your inbox and spam folder.";
    private static final String WRONG_CODE = "That code is not right. Check the email and try again.";

    private final PasswordResetRepository resets;
    private final UserRepository users;
    private final UserSessionRepository sessions;
    private final PasswordService passwords;
    private final PasswordResetMailer mailer;
    private final boolean exposeToken;

    /** Wrong tries per reset id. In memory is enough for one server; a restart only gives a fresh 5 tries. */
    private final Map<Long, Integer> wrongTries = new ConcurrentHashMap<>();

    public PasswordResetService(PasswordResetRepository resets, UserRepository users,
                                UserSessionRepository sessions, PasswordService passwords,
                                PasswordResetMailer mailer,
                                @Value("${app.password-reset.expose-token:false}") boolean exposeToken) {
        this.resets = resets;
        this.users = users;
        this.sessions = sessions;
        this.passwords = passwords;
        this.mailer = mailer;
        this.exposeToken = exposeToken;
    }

    @Transactional
    public PasswordResetResponse requestReset(PasswordResetRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        if (user == null) {
            return new PasswordResetResponse(GENERIC_MESSAGE, null);
        }

        LocalDateTime now = utcNow();
        PasswordReset latest = resets.findFirstByUser_UserIdOrderByResetIdDesc(user.getUserId()).orElse(null);
        if (latest != null && latest.getCreatedAt() != null
                && latest.getCreatedAt().isAfter(now.minus(RESEND_WAIT))) {
            // Too soon: keep the code that was just sent. Same reply, so this does not reveal the account.
            return new PasswordResetResponse(GENERIC_MESSAGE, null);
        }

        for (PasswordReset old : resets.findAllByUser_UserIdAndUsedAtIsNull(user.getUserId())) {
            old.setUsedAt(now);
            wrongTries.remove(old.getResetId());
        }

        String code = TokenUtil.generateResetCode();
        PasswordReset reset = new PasswordReset();
        reset.setUser(user);
        reset.setTokenHash(hash(user.getUserId(), code));
        reset.setExpiresAt(now.plusMinutes(CODE_VALID_MINUTES));
        resets.save(reset);

        String email = user.getEmail();
        String name = user.getFullName();
        afterCommit(() -> mailer.sendResetCodeAsync(email, name, code, CODE_VALID_MINUTES));
        return new PasswordResetResponse(GENERIC_MESSAGE, exposeToken ? display(code) : null);
    }

    /** Step 2. noRollbackFor: a wrong try or an expired code must still be SAVED as used/cancelled. */
    @Transactional(noRollbackFor = ApiException.class)
    public void verifyCode(VerifyResetCodeRequest request) {
        findUsableReset(request.email(), request.token(), utcNow());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(ResetPasswordRequest request) {
        passwords.checkMaxLength(request.newPassword());
        LocalDateTime now = utcNow();
        PasswordReset reset = findUsableReset(request.email(), request.token(), now);

        User user = reset.getUser();
        user.setPasswordHash(passwords.hash(request.newPassword()));
        user.setPasswordSalt(null);
        user.setPasswordAlgo(PasswordService.BCRYPT);
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        reset.setUsedAt(now);
        wrongTries.remove(reset.getResetId());
        sessions.deleteByUserId(user.getUserId());            // log out every device that had the old password
    }

    private PasswordReset findUsableReset(String email, String typedCode, LocalDateTime now) {
        User user = email == null ? null : users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (user == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, WRONG_CODE);
        }
        PasswordReset reset = resets.findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(user.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "This code has expired or was already used. Request a new code."));
        if (!reset.getExpiresAt().isAfter(now)) {
            reset.setUsedAt(now);
            wrongTries.remove(reset.getResetId());
            throw new ApiException(HttpStatus.BAD_REQUEST, "This code has expired. Request a new code.");
        }

        String code = TokenUtil.normalizeResetCode(typedCode);
        if (code == null || !TokenUtil.sameHash(hash(user.getUserId(), code), reset.getTokenHash())) {
            if (wrongTries.size() > 10_000) {
                wrongTries.clear();                           // never let abandoned entries pile up
            }
            int tries = wrongTries.merge(reset.getResetId(), 1, Integer::sum);
            if (tries >= MAX_WRONG_TRIES) {
                reset.setUsedAt(now);
                wrongTries.remove(reset.getResetId());
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many wrong codes. This code is cancelled. Request a new code.");
            }
            int left = MAX_WRONG_TRIES - tries;
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    WRONG_CODE + " " + left + (left == 1 ? " try left." : " tries left."));
        }
        return reset;
    }

    /** The user id is part of the hash, so the same code for two users gives two different hashes. */
    static String hash(Integer userId, String code) {
        return TokenUtil.sha256Hex(userId + ":" + code);
    }

    private static String display(String code) {
        return code.substring(0, 4) + "-" + code.substring(4);
    }

    /** Send the e-mail only once the code is really saved; without a transaction (unit tests) send now. */
    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}

package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String CODE = "K7M2Q9XP";

    @Mock
    private PasswordResetRepository resets;
    @Mock
    private UserRepository users;
    @Mock
    private UserSessionRepository sessions;
    @Mock
    private PasswordService passwords;
    @Mock
    private PasswordResetMailer mailer;

    private PasswordResetService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(resets, users, sessions, passwords, mailer, true);
        user = new User();
        user.setUserId(7);
        user.setEmail(EMAIL);
        user.setFullName("Test User");
    }

    private PasswordReset activeReset(int minutesLeft) {
        PasswordReset reset = new PasswordReset();
        reset.setResetId(11L);
        reset.setUser(user);
        reset.setTokenHash(PasswordResetService.hash(7, CODE));
        reset.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(minutesLeft));
        return reset;
    }

    @Test
    void generatedCodesAreShortAndUnambiguous() {
        for (int i = 0; i < 200; i++) {
            String code = TokenUtil.generateResetCode();
            assertEquals(8, code.length());
            assertTrue(code.chars().allMatch(c -> TokenUtil.RESET_ALPHABET.indexOf(c) >= 0));
        }
        assertEquals(CODE, TokenUtil.normalizeResetCode(" k7m2-q9xp "));
        assertNull(TokenUtil.normalizeResetCode("K7M2Q9X"));
        assertNull(TokenUtil.normalizeResetCode("K7M2Q9X0"));
    }

    @Test
    void unknownEmailGetsGenericResponseAndNoCode() {
        when(users.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        PasswordResetResponse response = service.requestReset(new PasswordResetRequest("missing@example.com"));

        assertNotNull(response.message());
        assertNull(response.resetToken());
        verify(mailer, never()).sendResetCodeAsync(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void knownEmailStoresHashOnlyAndEmailsTheCode() {
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(resets.findFirstByUser_UserIdOrderByResetIdDesc(7)).thenReturn(Optional.empty());
        when(resets.findAllByUser_UserIdAndUsedAtIsNull(7)).thenReturn(List.of());
        when(resets.save(any(PasswordReset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PasswordResetResponse response = service.requestReset(new PasswordResetRequest(EMAIL));

        assertNotNull(response.resetToken());
        assertEquals(9, response.resetToken().length());          // XXXX-XXXX
        String code = TokenUtil.normalizeResetCode(response.resetToken());
        verify(resets).save(org.mockito.ArgumentMatchers.argThat(reset ->
                reset.getTokenHash().equals(PasswordResetService.hash(7, code))
                        && reset.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(14))));
        verify(mailer).sendResetCodeAsync(eq(EMAIL), eq("Test User"), eq(code),
                eq(PasswordResetService.CODE_VALID_MINUTES));
    }

    @Test
    void secondRequestWithinAMinuteSendsNothing() {
        PasswordReset recent = activeReset(15);
        recent.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(10));
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(resets.findFirstByUser_UserIdOrderByResetIdDesc(7)).thenReturn(Optional.of(recent));

        PasswordResetResponse response = service.requestReset(new PasswordResetRequest(EMAIL));

        assertNull(response.resetToken());
        verify(resets, never()).save(any(PasswordReset.class));
        verify(mailer, never()).sendResetCodeAsync(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void rightCodeVerifiesAndChangesPasswordAndRevokesSessions() {
        PasswordReset reset = activeReset(10);
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(resets.findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(7)).thenReturn(Optional.of(reset));
        when(passwords.hash("NewPass123")).thenReturn("$2a$12$hashed");

        service.verifyCode(new VerifyResetCodeRequest(EMAIL, "k7m2-q9xp"));
        service.resetPassword(new ResetPasswordRequest(EMAIL, "K7M2-Q9XP", "NewPass123"));

        assertEquals("$2a$12$hashed", user.getPasswordHash());
        assertEquals(PasswordService.BCRYPT, user.getPasswordAlgo());
        assertEquals(0, user.getFailedLoginCount());
        assertNotNull(reset.getUsedAt());
        verify(sessions).deleteByUserId(7);
    }

    @Test
    void fiveWrongCodesCancelTheReset() {
        PasswordReset reset = activeReset(10);
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(resets.findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(7)).thenReturn(Optional.of(reset));

        for (int i = 1; i < 5; i++) {
            ApiException error = assertThrows(ApiException.class,
                    () -> service.verifyCode(new VerifyResetCodeRequest(EMAIL, "AAAA-AAAA")));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
            assertNull(reset.getUsedAt());
        }
        ApiException last = assertThrows(ApiException.class,
                () -> service.verifyCode(new VerifyResetCodeRequest(EMAIL, "AAAA-AAAA")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, last.getStatus());
        assertNotNull(reset.getUsedAt());
    }

    @Test
    void expiredCodeIsRejected() {
        PasswordReset reset = activeReset(-1);
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(resets.findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(7)).thenReturn(Optional.of(reset));

        ApiException error = assertThrows(ApiException.class,
                () -> service.resetPassword(new ResetPasswordRequest(EMAIL, CODE, "NewPass123")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertNotNull(reset.getUsedAt());
    }

    @Test
    void codeOfAnotherAccountDoesNotWork() {
        User other = new User();
        other.setUserId(8);
        PasswordReset otherReset = new PasswordReset();
        otherReset.setResetId(12L);
        otherReset.setUser(other);
        otherReset.setTokenHash(PasswordResetService.hash(7, CODE));   // user 7's code
        otherReset.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        when(users.findByEmailIgnoreCase("other@example.com")).thenReturn(Optional.of(other));
        when(resets.findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(8)).thenReturn(Optional.of(otherReset));

        assertThrows(ApiException.class,
                () -> service.verifyCode(new VerifyResetCodeRequest("other@example.com", CODE)));
    }
}

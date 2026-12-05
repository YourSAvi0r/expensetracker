package com.expensetracker.controller;

import com.expensetracker.dto.MessageResponse;
import com.expensetracker.dto.PasswordResetRequest;
import com.expensetracker.dto.PasswordResetResponse;
import com.expensetracker.dto.ResetPasswordRequest;
import com.expensetracker.dto.VerifyResetCodeRequest;
import com.expensetracker.service.PasswordResetService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 *   POST /api/auth/password-reset/request  {email}                       -> code e-mailed
 *   POST /api/auth/password-reset/verify   {email, token}                -> 200 when the code is right
 *   POST /api/auth/password-reset/confirm  {email, token, newPassword}   -> password changed
 */
@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {

    private final PasswordResetService resetService;

    public PasswordResetController(PasswordResetService resetService) {
        this.resetService = resetService;
    }

    @PostMapping("/request")
    public PasswordResetResponse requestReset(@Valid @RequestBody PasswordResetRequest request) {
        return resetService.requestReset(request);
    }

    @PostMapping("/verify")
    public MessageResponse verify(@Valid @RequestBody VerifyResetCodeRequest request) {
        resetService.verifyCode(request);
        return new MessageResponse("Code verified. Choose a new password.");
    }

    @PostMapping("/confirm")
    public MessageResponse confirmReset(@Valid @RequestBody ResetPasswordRequest request) {
        resetService.resetPassword(request);
        return new MessageResponse("Password changed. You can log in with your new password.");
    }
}

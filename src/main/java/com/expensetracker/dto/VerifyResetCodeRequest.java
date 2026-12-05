package com.expensetracker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Step 2 of the reset: check the e-mailed code before the user types a new password. */
public record VerifyResetCodeRequest(
        @NotBlank(message = "Enter your email.")
        @Email(message = "Enter a valid email.")
        String email,
        @NotBlank(message = "Enter the reset code from your email.")
        @Size(max = 20, message = "Enter the 8-character code from your email.")
        String token) {
}

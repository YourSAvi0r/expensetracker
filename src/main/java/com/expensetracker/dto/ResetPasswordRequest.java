package com.expensetracker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Step 3 of the reset: the e-mail and the (already verified) code, plus the new password. */
public record ResetPasswordRequest(
        @NotBlank(message = "Enter your email.")
        @Email(message = "Enter a valid email.")
        String email,
        @NotBlank(message = "Enter the reset code from your email.")
        @Size(max = 20, message = "Enter the 8-character code from your email.")
        String token,
        @NotBlank(message = "Enter a new password.")
        @Size(min = 8, max = 128, message = "Password must be 8 to 128 characters.")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                message = "Password must contain a letter and a number.")
        String newPassword) {
}

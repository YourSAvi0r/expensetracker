package com.expensetracker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PasswordResetRequest(
        @NotBlank(message = "Enter your email.")
        @Email(message = "Enter a valid email.")
        String email) {
}

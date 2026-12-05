package com.expensetracker.dto;

public record PasswordResetResponse(
        String message,
        String resetToken) {
}

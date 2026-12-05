package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeleteAccountRequest(
        @NotBlank(message = "Enter your password.")
        @Size(max = 128, message = "Password is too long.")
        String password) {
}

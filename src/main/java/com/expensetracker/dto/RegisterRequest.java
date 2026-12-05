package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * JSON sent by the sign-up form. The rules copy the website: all fields required, a valid-looking
 * e-mail, and a password of 8+ characters containing a letter and a number. The server repeats every
 * check because browser checks can be bypassed.
 */
public record RegisterRequest(

        @NotBlank(message = "Enter your full name.")
        @Size(max = 100, message = "Full name can have at most 100 characters.")
        String fullName,

        @NotBlank(message = "Enter a username.")
        @Size(min = 3, max = 50, message = "Username must be 3 to 50 characters.")
        @Pattern(regexp = "^[A-Za-z0-9._-]*$",
                message = "Username may contain only letters, numbers, dot, underscore and hyphen.")
        String username,

        @NotBlank(message = "Enter your e-mail address.")
        @Size(max = 255, message = "E-mail can have at most 255 characters.")
        @Pattern(regexp = "^\\S+@\\S+\\.\\S+$", message = "Enter a valid email address.")
        String email,

        @NotBlank(message = "Enter a password.")
        @Size(min = 8, max = 72, message = "Use 8 to 72 characters with a letter and a number.")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$",
                message = "Use at least 8 characters with a letter and a number.")
        String password) {
}

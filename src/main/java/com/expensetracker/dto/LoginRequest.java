package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** JSON sent by the login form. "identifier" is the e-mail OR the username, like the website's single box. */
public record LoginRequest(

        @NotBlank(message = "Enter your email or username.")
        @Size(max = 255, message = "Email or username is too long.")
        String identifier,

        @NotBlank(message = "Enter your password.")
        @Size(max = 128, message = "Password is too long.")
        String password,

        /** Optional. true = stay signed in for several days (the website's "Remember me" tick box). */
        Boolean rememberMe) {
}

package com.expensetracker.dto;

import com.expensetracker.entity.enums.MenuStyle;
import com.expensetracker.entity.enums.ThemeMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ProfileRequest(
        @NotBlank(message = "Enter your full name.")
        @Size(max = 100, message = "Full name must be 100 characters or fewer.")
        String fullName,
        @NotBlank(message = "Enter your email.")
        @Email(message = "Enter a valid email.")
        String email,
        @NotNull(message = "Enter the minimum balance.")
        @DecimalMin(value = "0.00", message = "Minimum balance cannot be negative.")
        @Digits(integer = 8, fraction = 2,
                message = "Minimum balance must have up to 8 whole digits and 2 decimals.")
        BigDecimal minBalance,
        @NotNull(message = "Choose a theme.")
        ThemeMode theme,
        @NotNull(message = "Choose a menu style.")
        MenuStyle menuStyle,
        @NotNull(message = "Choose whether menu descriptions are shown.")
        Boolean menuShowDesc,
        List<String> menuHidden,
        List<String> menuOrder) {
}

package com.expensetracker.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record BudgetRequest(
        @NotNull(message = "Choose a category.")
        @Positive(message = "Choose a valid category.")
        Integer categoryId,
        @NotBlank(message = "Enter a month.")
        @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Month must use YYYY-MM format.")
        String monthYear,
        @NotNull(message = "Enter a budget limit.")
        @DecimalMin(value = "0.01", message = "Budget limit must be above zero.")
        @Digits(integer = 8, fraction = 2,
                message = "Budget limit must have up to 8 whole digits and 2 decimals.")
        BigDecimal limitAmount) {
}

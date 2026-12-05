package com.expensetracker.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record LoanPaymentRequest(
        @NotNull(message = "Enter the payment amount.")
        @DecimalMin(value = "0.01", message = "Payment amount must be above zero.")
        @Digits(integer = 8, fraction = 2,
                message = "Payment amount must have up to 8 whole digits and 2 decimals.")
        BigDecimal amount) {
}

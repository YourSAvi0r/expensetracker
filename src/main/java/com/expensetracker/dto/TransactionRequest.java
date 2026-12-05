package com.expensetracker.dto;

import com.expensetracker.entity.enums.EntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionRequest(
        @NotNull(message = "Choose Income or Expense.")
        EntryType type,
        @NotNull(message = "Choose a category.")
        @Positive(message = "Choose a valid category.")
        Integer categoryId,
        @NotNull(message = "Enter an amount.")
        @DecimalMin(value = "0.01", message = "Amount must be above zero.")
        @Digits(integer = 8, fraction = 2, message = "Amount must have up to 8 whole digits and 2 decimals.")
        BigDecimal amount,
        @NotNull(message = "Enter a transaction date.")
        LocalDate txnDate,
        @NotNull(message = "Enter a payment mode.")
        @Size(max = 30, message = "Payment mode must be 30 characters or fewer.")
        String paymentMode,
        @NotNull(message = "Note cannot be null.")
        @Size(max = 255, message = "Note must be 255 characters or fewer.")
        String note) {
}

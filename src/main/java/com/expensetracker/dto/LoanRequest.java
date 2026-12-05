package com.expensetracker.dto;

import com.expensetracker.entity.enums.LoanType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanRequest(
        @NotBlank(message = "Enter the person's name.")
        @Size(max = 60, message = "Person name must be 60 characters or fewer.")
        String personName,
        @NotNull(message = "Choose borrowed or lent.")
        LoanType loanType,
        @NotNull(message = "Enter the loan amount.")
        @DecimalMin(value = "0.01", message = "Loan amount must be above zero.")
        @Digits(integer = 8, fraction = 2,
                message = "Loan amount must have up to 8 whole digits and 2 decimals.")
        BigDecimal amount,
        LocalDate dueDate,
        @NotNull(message = "Enter a colour.")
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Colour must use the format #RRGGBB.")
        String color) {
}

package com.expensetracker.dto;

import java.math.BigDecimal;

public record UserBalanceResponse(
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal balance,
        BigDecimal minimumBalance,
        boolean belowMinimum) {
}

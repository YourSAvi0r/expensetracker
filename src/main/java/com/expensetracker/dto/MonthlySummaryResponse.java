package com.expensetracker.dto;

import java.math.BigDecimal;

public record MonthlySummaryResponse(
        String monthYear,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal savings,
        long transactionCount,
        BigDecimal savingsRatePct) {
}

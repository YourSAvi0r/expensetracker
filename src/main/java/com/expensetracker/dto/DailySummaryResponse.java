package com.expensetracker.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailySummaryResponse(
        LocalDate date,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        long transactionCount) {
}

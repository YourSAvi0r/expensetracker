package com.expensetracker.dto;

import java.math.BigDecimal;

public record BudgetVsActualResponse(
        Integer budgetId,
        Integer categoryId,
        String categoryName,
        String categoryColor,
        String monthYear,
        BigDecimal limitAmount,
        BigDecimal spent,
        BigDecimal balance,
        BigDecimal percentUsed,
        String status) {
}

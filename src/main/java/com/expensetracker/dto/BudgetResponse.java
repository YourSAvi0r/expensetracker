package com.expensetracker.dto;

import java.math.BigDecimal;

public record BudgetResponse(
        Integer budgetId,
        Integer categoryId,
        String categoryName,
        String categoryColor,
        String monthYear,
        BigDecimal limitAmount,
        BigDecimal spentAmount,
        BigDecimal balance,
        BigDecimal percentUsed,
        String status) {
}

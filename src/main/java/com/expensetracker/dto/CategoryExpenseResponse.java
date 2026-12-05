package com.expensetracker.dto;

import java.math.BigDecimal;

public record CategoryExpenseResponse(
        Integer categoryId,
        String categoryName,
        String categoryColor,
        BigDecimal totalSpent,
        BigDecimal sharePct) {
}

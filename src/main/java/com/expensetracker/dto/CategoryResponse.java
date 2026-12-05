package com.expensetracker.dto;

import com.expensetracker.entity.enums.EntryType;

public record CategoryResponse(
        Integer categoryId,
        String categoryName,
        EntryType type,
        String color,
        long transactionCount) {
}

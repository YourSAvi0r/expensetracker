package com.expensetracker.dto;

import com.expensetracker.entity.enums.EntryType;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionResponse(
        Long transactionId,
        EntryType type,
        Integer categoryId,
        String categoryName,
        String categoryColor,
        BigDecimal amount,
        LocalDate txnDate,
        String paymentMode,
        String note) {
}

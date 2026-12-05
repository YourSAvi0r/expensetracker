package com.expensetracker.dto;

import com.expensetracker.entity.enums.LoanType;
import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanResponse(
        Integer loanId,
        String personName,
        LoanType loanType,
        BigDecimal amount,
        BigDecimal amountPaid,
        BigDecimal amountRemaining,
        BigDecimal percentPaid,
        LocalDate dueDate,
        Long daysToDue,
        String status,
        String color) {
}

package com.expensetracker.dto;

import java.util.List;

public record AnalyticsDashboardResponse(
        String monthYear,
        MonthlySummaryResponse monthlySummary,
        UserBalanceResponse balance,
        List<CategoryExpenseResponse> categoryExpenses,
        List<BudgetVsActualResponse> budgets,
        List<DailySummaryResponse> daily) {
}

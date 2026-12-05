package com.expensetracker.repository;

import com.expensetracker.dto.BudgetVsActualResponse;
import com.expensetracker.dto.CategoryExpenseResponse;
import com.expensetracker.dto.DailySummaryResponse;
import com.expensetracker.dto.MonthlySummaryResponse;
import com.expensetracker.dto.UserBalanceResponse;
import java.util.List;

public interface AnalyticsRepository {

    MonthlySummaryResponse findMonthlySummary(Integer userId, String monthYear);

    List<MonthlySummaryResponse> findMonthlyTrend(Integer userId, String year);

    List<CategoryExpenseResponse> findCategoryExpenses(Integer userId, String monthYear);

    List<BudgetVsActualResponse> findBudgetsVsActual(Integer userId, String monthYear);

    List<DailySummaryResponse> findDailySummary(Integer userId, String monthYear);

    UserBalanceResponse findUserBalance(Integer userId);
}

package com.expensetracker.service;

import com.expensetracker.dto.AnalyticsDashboardResponse;
import com.expensetracker.dto.CategoryExpenseResponse;
import com.expensetracker.dto.DailySummaryResponse;
import com.expensetracker.dto.MonthlySummaryResponse;
import com.expensetracker.dto.UserBalanceResponse;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.AnalyticsRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {

    private final AnalyticsRepository analytics;

    public AnalyticsService(AnalyticsRepository analytics) {
        this.analytics = analytics;
    }

    public AnalyticsDashboardResponse dashboard(Integer userId, String monthYear) {
        String month = validateMonth(monthYear);
        return new AnalyticsDashboardResponse(
                month,
                analytics.findMonthlySummary(userId, month),
                analytics.findUserBalance(userId),
                analytics.findCategoryExpenses(userId, month),
                analytics.findBudgetsVsActual(userId, month),
                analytics.findDailySummary(userId, month));
    }

    public MonthlySummaryResponse month(Integer userId, String monthYear) {
        return analytics.findMonthlySummary(userId, validateMonth(monthYear));
    }

    public List<MonthlySummaryResponse> year(Integer userId, String year) {
        if (!year.matches("^\\d{4}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Year must use YYYY format.",
                    Map.of("year", "Choose a four-digit year."));
        }
        return analytics.findMonthlyTrend(userId, year);
    }

    public List<CategoryExpenseResponse> categories(Integer userId, String monthYear) {
        return analytics.findCategoryExpenses(userId, validateMonth(monthYear));
    }

    public List<com.expensetracker.dto.BudgetVsActualResponse> budgets(
            Integer userId, String monthYear) {
        return analytics.findBudgetsVsActual(userId, validateMonth(monthYear));
    }

    public List<DailySummaryResponse> daily(Integer userId, String monthYear) {
        return analytics.findDailySummary(userId, validateMonth(monthYear));
    }

    public UserBalanceResponse balance(Integer userId) {
        return analytics.findUserBalance(userId);
    }

    private String validateMonth(String monthYear) {
        if (!monthYear.matches("^\\d{4}-(0[1-9]|1[0-2])$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Month must use YYYY-MM format.",
                    Map.of("month", "Choose a month in YYYY-MM format."));
        }
        return monthYear;
    }
}

package com.expensetracker.controller;

import com.expensetracker.dto.AnalyticsDashboardResponse;
import com.expensetracker.dto.CategoryExpenseResponse;
import com.expensetracker.dto.DailySummaryResponse;
import com.expensetracker.dto.MonthlySummaryResponse;
import com.expensetracker.dto.UserBalanceResponse;
import com.expensetracker.dto.BudgetVsActualResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.AnalyticsService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/dashboard")
    public AnalyticsDashboardResponse dashboard(@AuthenticationPrincipal AuthenticatedUser me,
                                                @RequestParam String month) {
        return analyticsService.dashboard(me.userId(), month);
    }

    @GetMapping("/month")
    public MonthlySummaryResponse month(@AuthenticationPrincipal AuthenticatedUser me,
                                        @RequestParam String month) {
        return analyticsService.month(me.userId(), month);
    }

    @GetMapping("/year")
    public List<MonthlySummaryResponse> year(@AuthenticationPrincipal AuthenticatedUser me,
                                             @RequestParam String year) {
        return analyticsService.year(me.userId(), year);
    }

    @GetMapping("/categories")
    public List<CategoryExpenseResponse> categories(@AuthenticationPrincipal AuthenticatedUser me,
                                                    @RequestParam String month) {
        return analyticsService.categories(me.userId(), month);
    }

    @GetMapping("/budgets")
    public List<BudgetVsActualResponse> budgets(@AuthenticationPrincipal AuthenticatedUser me,
                                                @RequestParam String month) {
        return analyticsService.budgets(me.userId(), month);
    }

    @GetMapping("/daily")
    public List<DailySummaryResponse> daily(@AuthenticationPrincipal AuthenticatedUser me,
                                            @RequestParam String month) {
        return analyticsService.daily(me.userId(), month);
    }

    @GetMapping("/balance")
    public UserBalanceResponse balance(@AuthenticationPrincipal AuthenticatedUser me) {
        return analyticsService.balance(me.userId());
    }
}

package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.AnalyticsDashboardResponse;
import com.expensetracker.dto.MonthlySummaryResponse;
import com.expensetracker.dto.UserBalanceResponse;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.AnalyticsRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private AnalyticsRepository analytics;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(analytics);
    }

    @Test
    void buildsDashboardWithAllReportSections() {
        MonthlySummaryResponse monthly = new MonthlySummaryResponse(
                "2026-11", new BigDecimal("1000.00"), new BigDecimal("400.00"),
                new BigDecimal("600.00"), 5, new BigDecimal("60.0"));
        UserBalanceResponse balance = new UserBalanceResponse(
                new BigDecimal("5000.00"), new BigDecimal("2000.00"),
                new BigDecimal("3000.00"), new BigDecimal("500.00"), false);
        when(analytics.findMonthlySummary(7, "2026-11")).thenReturn(monthly);
        when(analytics.findUserBalance(7)).thenReturn(balance);
        when(analytics.findCategoryExpenses(7, "2026-11")).thenReturn(List.of());
        when(analytics.findBudgetsVsActual(7, "2026-11")).thenReturn(List.of());
        when(analytics.findDailySummary(7, "2026-11")).thenReturn(List.of());

        AnalyticsDashboardResponse dashboard = service.dashboard(7, "2026-11");

        assertEquals("2026-11", dashboard.monthYear());
        assertEquals(monthly, dashboard.monthlySummary());
        assertEquals(balance, dashboard.balance());
    }

    @Test
    void rejectsInvalidMonth() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.dashboard(7, "11-2026"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void rejectsInvalidYear() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.year(7, "26"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void returnsMonthlyRepositoryResult() {
        MonthlySummaryResponse monthly = new MonthlySummaryResponse(
                "2026-11", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO);
        when(analytics.findMonthlySummary(7, "2026-11")).thenReturn(monthly);

        assertEquals(monthly, service.month(7, "2026-11"));
        verify(analytics).findMonthlySummary(7, "2026-11");
    }

    @Test
    void passesUserIdToBalanceQuery() {
        UserBalanceResponse balance = new UserBalanceResponse(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false);
        when(analytics.findUserBalance(7)).thenReturn(balance);

        assertEquals(balance, service.balance(7));
        verify(analytics).findUserBalance(7);
    }
}

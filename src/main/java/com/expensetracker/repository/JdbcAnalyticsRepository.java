package com.expensetracker.repository;

import com.expensetracker.dto.BudgetVsActualResponse;
import com.expensetracker.dto.CategoryExpenseResponse;
import com.expensetracker.dto.DailySummaryResponse;
import com.expensetracker.dto.MonthlySummaryResponse;
import com.expensetracker.dto.UserBalanceResponse;
import java.sql.Date;
import java.time.YearMonth;
import java.util.List;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAnalyticsRepository implements AnalyticsRepository {

    private final JdbcTemplate jdbc;

    public JdbcAnalyticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public MonthlySummaryResponse findMonthlySummary(Integer userId, String monthYear) {
        try {
            return jdbc.queryForObject("""
                    select month_year, total_income, total_expense, savings,
                           transaction_count, savings_rate_pct
                    from v_monthly_summary
                    where user_id = ? and month_year = ?
                    """, (rs, rowNum) -> new MonthlySummaryResponse(
                    rs.getString("month_year"),
                    rs.getBigDecimal("total_income"),
                    rs.getBigDecimal("total_expense"),
                    rs.getBigDecimal("savings"),
                    rs.getLong("transaction_count"),
                    rs.getBigDecimal("savings_rate_pct")),
                    userId, monthYear);
        } catch (EmptyResultDataAccessException ex) {
            return new MonthlySummaryResponse(monthYear,
                    java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                    java.math.BigDecimal.ZERO, 0, java.math.BigDecimal.ZERO);
        }
    }

    @Override
    public List<MonthlySummaryResponse> findMonthlyTrend(Integer userId, String year) {
        return jdbc.query("""
                select month_year, total_income, total_expense, savings,
                       transaction_count, savings_rate_pct
                from v_monthly_summary
                where user_id = ? and month_year >= ? and month_year <= ?
                order by month_year
                """, (rs, rowNum) -> new MonthlySummaryResponse(
                rs.getString("month_year"),
                rs.getBigDecimal("total_income"),
                rs.getBigDecimal("total_expense"),
                rs.getBigDecimal("savings"),
                rs.getLong("transaction_count"),
                rs.getBigDecimal("savings_rate_pct")),
                userId, year + "-01", year + "-12");
    }

    @Override
    public List<CategoryExpenseResponse> findCategoryExpenses(Integer userId, String monthYear) {
        return jdbc.query("""
                select category_id, category_name, color, total_spent, share_pct
                from v_category_expense
                where user_id = ? and month_year = ?
                order by total_spent desc
                """, (rs, rowNum) -> new CategoryExpenseResponse(
                rs.getInt("category_id"),
                rs.getString("category_name"),
                rs.getString("color"),
                rs.getBigDecimal("total_spent"),
                rs.getBigDecimal("share_pct")),
                userId, monthYear);
    }

    @Override
    public List<BudgetVsActualResponse> findBudgetsVsActual(Integer userId, String monthYear) {
        return jdbc.query("""
                select budget_id, category_id, category_name, color, month_year,
                       limit_amount, spent, balance, percent_used, status
                from v_budget_vs_actual
                where user_id = ? and month_year = ?
                order by category_name
                """, (rs, rowNum) -> new BudgetVsActualResponse(
                rs.getInt("budget_id"),
                rs.getInt("category_id"),
                rs.getString("category_name"),
                rs.getString("color"),
                rs.getString("month_year"),
                rs.getBigDecimal("limit_amount"),
                rs.getBigDecimal("spent"),
                rs.getBigDecimal("balance"),
                rs.getBigDecimal("percent_used"),
                rs.getString("status")),
                userId, monthYear);
    }

    @Override
    public List<DailySummaryResponse> findDailySummary(Integer userId, String monthYear) {
        YearMonth month = YearMonth.parse(monthYear);
        Date dateFrom = Date.valueOf(month.atDay(1));
        Date dateAfter = Date.valueOf(month.plusMonths(1).atDay(1));
        return jdbc.query("""
                select txn_date,
                       sum(case when type = 'Income' then amount else 0 end) as total_income,
                       sum(case when type = 'Expense' then amount else 0 end) as total_expense,
                       count(*) as transaction_count
                from v_transaction_history
                where user_id = ? and txn_date >= ? and txn_date < ?
                group by txn_date
                order by txn_date
                """, (rs, rowNum) -> new DailySummaryResponse(
                rs.getDate("txn_date").toLocalDate(),
                rs.getBigDecimal("total_income"),
                rs.getBigDecimal("total_expense"),
                rs.getLong("transaction_count")),
                userId, dateFrom, dateAfter);
    }

    @Override
    public UserBalanceResponse findUserBalance(Integer userId) {
        try {
            return jdbc.queryForObject("""
                    select total_income, total_expense, balance, min_balance, below_minimum
                    from v_user_balance
                    where user_id = ?
                    """, (rs, rowNum) -> new UserBalanceResponse(
                    rs.getBigDecimal("total_income"),
                    rs.getBigDecimal("total_expense"),
                    rs.getBigDecimal("balance"),
                    rs.getBigDecimal("min_balance"),
                    rs.getInt("below_minimum") == 1),
                    userId);
        } catch (EmptyResultDataAccessException ex) {
            return new UserBalanceResponse(
                    java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                    java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, false);
        }
    }
}

package com.expensetracker.service;

import com.expensetracker.dto.BudgetRequest;
import com.expensetracker.dto.BudgetResponse;
import com.expensetracker.entity.Budget;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.BudgetRepository;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    private final BudgetRepository budgets;
    private final CategoryRepository categories;
    private final TransactionRepository transactions;
    private final ActivityLogService activityLogs;

    public BudgetService(BudgetRepository budgets, CategoryRepository categories,
                         TransactionRepository transactions) {
        this(budgets, categories, transactions, null);
    }

    @Autowired
    public BudgetService(BudgetRepository budgets, CategoryRepository categories,
                         TransactionRepository transactions, ActivityLogService activityLogs) {
        this.budgets = budgets;
        this.categories = categories;
        this.transactions = transactions;
        this.activityLogs = activityLogs;
    }

    @Transactional(readOnly = true)
    public List<BudgetResponse> list(Integer userId, String monthYear) {
        List<Budget> found = monthYear == null
                ? budgets.findAllByCategory_User_UserIdOrderByMonthYearDescCategory_CategoryNameAsc(userId)
                : budgets.findAllByCategory_User_UserIdAndMonthYearOrderByCategory_CategoryNameAsc(
                        userId, validateMonth(monthYear));
        // "Spent" for every budget of a month comes from ONE grouped query (was one query per budget).
        Map<String, Map<Integer, BigDecimal>> spentByMonth = new HashMap<>();
        for (Budget budget : found) {
            spentByMonth.computeIfAbsent(budget.getMonthYear(), month -> spentPerCategory(userId, month));
        }
        return found.stream()
                .map(budget -> toResponse(budget, spentByMonth.get(budget.getMonthYear())
                        .getOrDefault(budget.getCategory().getCategoryId(), BigDecimal.ZERO)))
                .toList();
    }

    private Map<Integer, BigDecimal> spentPerCategory(Integer userId, String monthYear) {
        YearMonth month = YearMonth.parse(monthYear);
        Map<Integer, BigDecimal> spent = new HashMap<>();
        for (Object[] row : transactions.sumPerCategoryBetween(
                userId, EntryType.Expense, month.atDay(1), month.plusMonths(1).atDay(1))) {
            spent.put(((Number) row[0]).intValue(),
                    row[1] instanceof BigDecimal amount ? amount : new BigDecimal(String.valueOf(row[1])));
        }
        return spent;
    }

    @Transactional(readOnly = true)
    public BudgetResponse get(Integer userId, Integer budgetId) {
        return toResponse(userId, findOwnedBudget(userId, budgetId));
    }

    @Transactional
    public BudgetResponse create(Integer userId, BudgetRequest request) {
        String monthYear = validateMonth(request.monthYear());
        Category category = findOwnedExpenseCategory(userId, request.categoryId());
        rejectDuplicate(category.getCategoryId(), monthYear, null);

        Budget budget = new Budget();
        budget.setCategory(category);
        budget.setCategoryType(EntryType.Expense);
        budget.setMonthYear(monthYear);
        budget.setLimitAmount(request.limitAmount());
        Budget saved = budgets.saveAndFlush(budget);
        recordActivity(userId, ActivityAction.added,
                "Added budget " + saved.getLimitAmount() + " for " + saved.getMonthYear());
        return toResponse(userId, saved);
    }

    @Transactional
    public BudgetResponse update(Integer userId, Integer budgetId, BudgetRequest request) {
        Budget budget = findOwnedBudget(userId, budgetId);
        String monthYear = validateMonth(request.monthYear());
        Category category = findOwnedExpenseCategory(userId, request.categoryId());
        if (!category.getCategoryId().equals(budget.getCategory().getCategoryId())) {
            // category_id is not updatable (composite key with the category type in MySQL).
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "A budget cannot move to another category. Delete it and add a new one.",
                    Map.of("categoryId", "Keep the same category."));
        }
        rejectDuplicate(category.getCategoryId(), monthYear, budgetId);

        budget.setCategory(category);
        budget.setCategoryType(EntryType.Expense);
        budget.setMonthYear(monthYear);
        budget.setLimitAmount(request.limitAmount());
        Budget saved = budgets.saveAndFlush(budget);
        recordActivity(userId, ActivityAction.updated,
                "Updated budget " + saved.getLimitAmount() + " for " + saved.getMonthYear());
        return toResponse(userId, saved);
    }

    @Transactional
    public void delete(Integer userId, Integer budgetId) {
        Budget budget = findOwnedBudget(userId, budgetId);
        budgets.delete(budget);
        recordActivity(userId, ActivityAction.deleted,
                "Deleted budget " + budget.getLimitAmount() + " for " + budget.getMonthYear());
    }

    private Budget findOwnedBudget(Integer userId, Integer budgetId) {
        return budgets.findByBudgetIdAndCategory_User_UserId(budgetId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Budget not found."));
    }

    private Category findOwnedExpenseCategory(Integer userId, Integer categoryId) {
        Category category = categories.findByCategoryIdAndUser_UserId(categoryId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Choose a category that belongs to you."));
        if (category.getType() != EntryType.Expense) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Budgets can only be set on Expense categories.",
                    Map.of("categoryId", "Choose an Expense category."));
        }
        return category;
    }

    private void rejectDuplicate(Integer categoryId, String monthYear, Integer excludingBudgetId) {
        Budget duplicate = budgets.findByCategory_CategoryIdAndMonthYear(categoryId, monthYear).orElse(null);
        if (duplicate != null && !duplicate.getBudgetId().equals(excludingBudgetId)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A budget already exists for this category and month.");
        }
    }

    private String validateMonth(String monthYear) {
        if (!monthYear.matches("^\\d{4}-(0[1-9]|1[0-2])$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Month must use YYYY-MM format.",
                    Map.of("monthYear", "Choose a month in YYYY-MM format."));
        }
        return monthYear;
    }

    private BudgetResponse toResponse(Integer userId, Budget budget) {
        YearMonth month = YearMonth.parse(budget.getMonthYear());
        LocalDate dateFrom = month.atDay(1);
        LocalDate dateAfter = month.plusMonths(1).atDay(1);
        BigDecimal spent = transactions.sumByCategoryAndMonth(
                        userId, budget.getCategory().getCategoryId(), EntryType.Expense, dateFrom, dateAfter);
        return toResponse(budget, spent);
    }

    private static BudgetResponse toResponse(Budget budget, BigDecimal spent) {
        BigDecimal safeSpent = spent == null ? BigDecimal.ZERO : spent;
        BigDecimal balance = budget.getLimitAmount().subtract(safeSpent);
        BigDecimal percentUsed = safeSpent.multiply(BigDecimal.valueOf(100))
                .divide(budget.getLimitAmount(), 1, RoundingMode.HALF_UP);
        String status = safeSpent.compareTo(budget.getLimitAmount()) > 0
                ? "Exceeded"
                : percentUsed.compareTo(BigDecimal.valueOf(80)) >= 0 ? "Warning" : "On track";

        Category category = budget.getCategory();
        return new BudgetResponse(
                budget.getBudgetId(),
                category.getCategoryId(),
                category.getCategoryName(),
                category.getColor(),
                budget.getMonthYear(),
                budget.getLimitAmount(),
                safeSpent,
                balance,
                percentUsed,
                status);
    }

    private void recordActivity(Integer userId, ActivityAction action, String description) {
        if (activityLogs != null) {
            activityLogs.record(userId, action, ActivityEntityType.budget, description);
        }
    }
}

package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.BudgetRequest;
import com.expensetracker.dto.BudgetResponse;
import com.expensetracker.entity.Budget;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.BudgetRepository;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    @Mock
    private BudgetRepository budgets;
    @Mock
    private CategoryRepository categories;
    @Mock
    private TransactionRepository transactions;

    private BudgetService service;

    @BeforeEach
    void setUp() {
        service = new BudgetService(budgets, categories, transactions);
    }

    @Test
    void createsBudgetAndCalculatesExceededStatus() {
        Category category = expenseCategory();
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(budgets.findByCategory_CategoryIdAndMonthYear(12, "2026-11")).thenReturn(Optional.empty());
        when(budgets.saveAndFlush(any(Budget.class))).thenAnswer(invocation -> {
            Budget budget = invocation.getArgument(0);
            budget.setBudgetId(30);
            return budget;
        });
        when(transactions.sumByCategoryAndMonth(eq(7), eq(12), eq(EntryType.Expense), any(), any()))
                .thenReturn(new BigDecimal("120.00"));

        BudgetResponse response = service.create(7, new BudgetRequest(
                12, "2026-11", new BigDecimal("100.00")));

        assertEquals("Exceeded", response.status());
        assertEquals(new BigDecimal("-20.00"), response.balance());
        assertEquals(new BigDecimal("120.0"), response.percentUsed());
    }

    @Test
    void rejectsIncomeCategory() {
        Category category = new Category();
        category.setCategoryId(12);
        category.setType(EntryType.Income);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));

        ApiException error = assertThrows(ApiException.class, () -> service.create(
                7, new BudgetRequest(12, "2026-11", new BigDecimal("100.00"))));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(budgets, never()).saveAndFlush(any(Budget.class));
    }

    @Test
    void rejectsDuplicateCategoryMonth() {
        Category category = expenseCategory();
        Budget existing = new Budget();
        existing.setBudgetId(30);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(budgets.findByCategory_CategoryIdAndMonthYear(12, "2026-11"))
                .thenReturn(Optional.of(existing));

        ApiException error = assertThrows(ApiException.class, () -> service.create(
                7, new BudgetRequest(12, "2026-11", new BigDecimal("100.00"))));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(budgets, never()).saveAndFlush(any(Budget.class));
    }

    @Test
    void rejectsInvalidMonthFormat() {
        ApiException error = assertThrows(ApiException.class, () -> service.create(
                7, new BudgetRequest(12, "11-2026", new BigDecimal("100.00"))));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void returnsNotFoundForAnotherUsersBudget() {
        when(budgets.findByBudgetIdAndCategory_User_UserId(30, 7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.delete(7, 30));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        verify(budgets, never()).delete(any(Budget.class));
    }

    private Category expenseCategory() {
        Category category = new Category();
        category.setCategoryId(12);
        category.setCategoryName("Food");
        category.setType(EntryType.Expense);
        category.setColor("#AABBCC");
        return category;
    }
}

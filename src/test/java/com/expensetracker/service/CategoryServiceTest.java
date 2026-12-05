package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.CategoryRequest;
import com.expensetracker.dto.CategoryResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.BudgetRepository;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categories;
    @Mock
    private TransactionRepository transactions;
    @Mock
    private BudgetRepository budgets;
    @Mock
    private UserRepository users;

    private CategoryService service;

    @BeforeEach
    void setUp() {
        service = new CategoryService(categories, transactions, budgets, users);
    }

    @Test
    void createsTrimmedCategoryForAuthenticatedUser() {
        User user = new User();
        user.setUserId(7);
        when(categories.existsByUser_UserIdAndTypeAndCategoryNameIgnoreCase(7, EntryType.Expense, "Food"))
                .thenReturn(false);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(categories.saveAndFlush(any(Category.class))).thenAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            category.setCategoryId(12);
            return category;
        });
        when(transactions.countByCategory_CategoryId(12)).thenReturn(0L);

        CategoryResponse response = service.create(
                7, new CategoryRequest("  Food  ", EntryType.Expense, "#AABBCC"));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categories).saveAndFlush(saved.capture());
        assertEquals(7, saved.getValue().getUser().getUserId());
        assertEquals("Food", response.categoryName());
        assertEquals(EntryType.Expense, response.type());
        assertEquals(0L, response.transactionCount());
    }

    @Test
    void changingTypeIsRejectedWhenCategoryHasTransactions() {
        Category category = new Category();
        category.setCategoryId(12);
        category.setType(EntryType.Expense);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(categories.existsByUser_UserIdAndTypeAndCategoryNameIgnoreCaseAndCategoryIdNot(
                7, EntryType.Income, "Salary", 12)).thenReturn(false);
        when(transactions.countByCategory_CategoryId(12)).thenReturn(1L);

        ApiException error = assertThrows(ApiException.class, () -> service.update(
                7, 12, new CategoryRequest("Salary", EntryType.Income, null)));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(categories, never()).saveAndFlush(any(Category.class));
    }

    @Test
    void changingTypeIsRejectedWhenCategoryHasABudget() {
        Category category = new Category();
        category.setCategoryId(12);
        category.setType(EntryType.Expense);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(categories.existsByUser_UserIdAndTypeAndCategoryNameIgnoreCaseAndCategoryIdNot(
                7, EntryType.Income, "Salary", 12)).thenReturn(false);
        when(transactions.countByCategory_CategoryId(12)).thenReturn(0L);
        when(budgets.existsByCategory_CategoryId(12)).thenReturn(true);

        ApiException error = assertThrows(ApiException.class, () -> service.update(
                7, 12, new CategoryRequest("Salary", EntryType.Income, null)));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(categories, never()).saveAndFlush(any(Category.class));
    }

    @Test
    void deletingCategoryWithTransactionsIsRejected() {
        Category category = new Category();
        category.setCategoryId(12);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(transactions.countByCategory_CategoryId(12)).thenReturn(1L);

        ApiException error = assertThrows(ApiException.class, () -> service.delete(7, 12));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(categories, never()).delete(any(Category.class));
    }

    @Test
    void anotherUsersCategoryIsReportedAsNotFound() {
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.delete(7, 12));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        verify(categories, never()).delete(any(Category.class));
    }
}

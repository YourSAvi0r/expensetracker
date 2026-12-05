package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.TransactionRequest;
import com.expensetracker.dto.TransactionResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactions;
    @Mock
    private CategoryRepository categories;
    @Mock
    private UserRepository users;

    private TransactionService service;

    @BeforeEach
    void setUp() {
        service = new TransactionService(transactions, categories, users);
    }

    @Test
    void createsTransactionWithOwnedMatchingCategory() {
        User user = new User();
        user.setUserId(7);
        Category category = new Category();
        category.setCategoryId(12);
        category.setCategoryName("Food");
        category.setType(EntryType.Expense);
        category.setColor("#AABBCC");

        when(users.findById(7)).thenReturn(Optional.of(user));
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));
        when(transactions.saveAndFlush(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction transaction = invocation.getArgument(0);
            transaction.setTransactionId(55L);
            return transaction;
        });

        TransactionResponse response = service.create(7, new TransactionRequest(
                EntryType.Expense, 12, new BigDecimal("250.50"),
                LocalDate.of(2026, 11, 28), "UPI", "  Lunch  "));

        assertEquals(55L, response.transactionId());
        assertEquals("Food", response.categoryName());
        assertEquals("Lunch", response.note());
        verify(transactions).saveAndFlush(any(Transaction.class));
    }

    @Test
    void rejectsCategoryFromAnotherUser() {
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.create(
                7, new TransactionRequest(EntryType.Expense, 12, new BigDecimal("10.00"),
                        LocalDate.of(2026, 11, 28), "Cash", "")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(transactions, never()).saveAndFlush(any(Transaction.class));
    }

    @Test
    void rejectsCategoryTypeMismatch() {
        Category category = new Category();
        category.setCategoryId(12);
        category.setType(EntryType.Income);
        when(categories.findByCategoryIdAndUser_UserId(12, 7)).thenReturn(Optional.of(category));

        ApiException error = assertThrows(ApiException.class, () -> service.create(
                7, new TransactionRequest(EntryType.Expense, 12, new BigDecimal("10.00"),
                        LocalDate.of(2026, 11, 28), "Cash", "")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(transactions, never()).saveAndFlush(any(Transaction.class));
    }

    @Test
    void rejectsAnotherUsersTransactionForGetUpdateAndDelete() {
        when(transactions.findByTransactionIdAndUser_UserId(55L, 7)).thenReturn(Optional.empty());

        ApiException getError = assertThrows(ApiException.class, () -> service.get(7, 55L));
        assertEquals(HttpStatus.NOT_FOUND, getError.getStatus());

        verify(transactions, never()).delete(any(Transaction.class));
    }

    @Test
    void rejectsInvalidDateRange() {
        ApiException error = assertThrows(ApiException.class, () -> service.search(
                7, null, null, LocalDate.of(2026, 11, 29),
                LocalDate.of(2026, 11, 20), null));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(transactions, never()).search(any(), any(), any(), any(), any(), any());
    }
}

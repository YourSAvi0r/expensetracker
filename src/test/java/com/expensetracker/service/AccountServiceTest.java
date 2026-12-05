package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.DeleteAccountRequest;
import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.repository.UserSessionRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private TransactionRepository transactions;
    @Mock
    private UserSessionRepository sessions;
    @Mock
    private PasswordService passwords;

    private AccountService service;

    @BeforeEach
    void setUp() {
        service = new AccountService(users, transactions, sessions, passwords);
    }

    @Test
    void deletesAccountAfterPasswordVerification() {
        User user = new User();
        user.setUserId(7);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(passwords.matches(user, "Secret123")).thenReturn(true);

        service.deleteAccount(7, new DeleteAccountRequest("Secret123"));

        verify(transactions).deleteByUserId(7);
        verify(sessions).deleteByUserId(7);
        verify(users).delete(user);
        verify(users).flush();
    }

    @Test
    void rejectsWrongPasswordWithoutDeletingAnything() {
        User user = new User();
        user.setUserId(7);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(passwords.matches(user, "Wrong123")).thenReturn(false);

        ApiException error = assertThrows(ApiException.class,
                () -> service.deleteAccount(7, new DeleteAccountRequest("Wrong123")));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        verify(transactions, never()).deleteByUserId(7);
        verify(users, never()).delete(user);
    }

    @Test
    void rejectsDeletedOrMissingUser() {
        when(users.findById(7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> service.deleteAccount(7, new DeleteAccountRequest("Secret123")));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        verify(transactions, never()).deleteByUserId(7);
    }
}

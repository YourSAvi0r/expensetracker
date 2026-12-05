package com.expensetracker.service;

import com.expensetracker.dto.DeleteAccountRequest;
import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.repository.UserSessionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final UserRepository users;
    private final TransactionRepository transactions;
    private final UserSessionRepository sessions;
    private final PasswordService passwords;

    public AccountService(UserRepository users, TransactionRepository transactions,
                          UserSessionRepository sessions, PasswordService passwords) {
        this.users = users;
        this.transactions = transactions;
        this.sessions = sessions;
        this.passwords = passwords;
    }

    @Transactional
    public void deleteAccount(Integer userId, DeleteAccountRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "Please log in to continue."));
        if (!passwords.matches(user, request.password())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "Password is incorrect.");
        }

        // Explicitly remove transactions before the composite-FK parent is removed.
        transactions.deleteByUserId(userId);
        sessions.deleteByUserId(userId);
        users.delete(user);
        users.flush();
    }
}

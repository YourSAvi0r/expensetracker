package com.expensetracker.controller;

import com.expensetracker.dto.DeleteAccountRequest;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.security.SessionCookieManager;
import com.expensetracker.service.AccountService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;
    private final SessionCookieManager cookies;

    public AccountController(AccountService accountService, SessionCookieManager cookies) {
        this.accountService = accountService;
        this.cookies = cookies;
    }

    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser me,
                       @Valid @RequestBody DeleteAccountRequest request,
                       HttpServletResponse response) {
        accountService.deleteAccount(me.userId(), request);
        cookies.add(response, cookies.clear());
    }
}

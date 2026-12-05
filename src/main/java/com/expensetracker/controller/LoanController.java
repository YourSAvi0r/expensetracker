package com.expensetracker.controller;

import com.expensetracker.dto.LoanPaymentRequest;
import com.expensetracker.dto.LoanRequest;
import com.expensetracker.dto.LoanResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.LoanService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @GetMapping
    public List<LoanResponse> list(@AuthenticationPrincipal AuthenticatedUser me) {
        return loanService.list(me.userId());
    }

    @GetMapping("/{loanId}")
    public LoanResponse get(@AuthenticationPrincipal AuthenticatedUser me,
                            @PathVariable Integer loanId) {
        return loanService.get(me.userId(), loanId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LoanResponse create(@AuthenticationPrincipal AuthenticatedUser me,
                               @Valid @RequestBody LoanRequest request) {
        return loanService.create(me.userId(), request);
    }

    @PutMapping("/{loanId}")
    public LoanResponse update(@AuthenticationPrincipal AuthenticatedUser me,
                               @PathVariable Integer loanId,
                               @Valid @RequestBody LoanRequest request) {
        return loanService.update(me.userId(), loanId, request);
    }

    @PostMapping("/{loanId}/payments")
    public LoanResponse recordPayment(@AuthenticationPrincipal AuthenticatedUser me,
                                      @PathVariable Integer loanId,
                                      @Valid @RequestBody LoanPaymentRequest request) {
        return loanService.recordPayment(me.userId(), loanId, request);
    }

    @DeleteMapping("/{loanId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser me,
                       @PathVariable Integer loanId) {
        loanService.delete(me.userId(), loanId);
    }
}

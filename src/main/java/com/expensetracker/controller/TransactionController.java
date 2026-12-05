package com.expensetracker.controller;

import com.expensetracker.dto.TransactionRequest;
import com.expensetracker.dto.TransactionResponse;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.TransactionService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping
    public List<TransactionResponse> list(
            @AuthenticationPrincipal AuthenticatedUser me,
            @RequestParam(required = false) EntryType type,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String search) {
        if (type != null || categoryId != null || dateFrom != null || dateTo != null
                || (search != null && !search.trim().isEmpty())) {
            return transactionService.search(me.userId(), type, categoryId, dateFrom, dateTo, search);
        }
        return transactionService.list(me.userId());
    }

    @GetMapping("/{transactionId}")
    public TransactionResponse get(@AuthenticationPrincipal AuthenticatedUser me,
                                   @PathVariable Long transactionId) {
        return transactionService.get(me.userId(), transactionId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse create(@AuthenticationPrincipal AuthenticatedUser me,
                                      @Valid @RequestBody TransactionRequest request) {
        return transactionService.create(me.userId(), request);
    }

    @PutMapping("/{transactionId}")
    public TransactionResponse update(@AuthenticationPrincipal AuthenticatedUser me,
                                      @PathVariable Long transactionId,
                                      @Valid @RequestBody TransactionRequest request) {
        return transactionService.update(me.userId(), transactionId, request);
    }

    @DeleteMapping("/{transactionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser me,
                       @PathVariable Long transactionId) {
        transactionService.delete(me.userId(), transactionId);
    }
}

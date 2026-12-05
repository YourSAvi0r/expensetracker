package com.expensetracker.controller;

import com.expensetracker.dto.BudgetRequest;
import com.expensetracker.dto.BudgetResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.BudgetService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public List<BudgetResponse> list(@AuthenticationPrincipal AuthenticatedUser me,
                                     @RequestParam(required = false) String month) {
        return budgetService.list(me.userId(), month);
    }

    @GetMapping("/{budgetId}")
    public BudgetResponse get(@AuthenticationPrincipal AuthenticatedUser me,
                              @PathVariable Integer budgetId) {
        return budgetService.get(me.userId(), budgetId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetResponse create(@AuthenticationPrincipal AuthenticatedUser me,
                                 @Valid @RequestBody BudgetRequest request) {
        return budgetService.create(me.userId(), request);
    }

    @PutMapping("/{budgetId}")
    public BudgetResponse update(@AuthenticationPrincipal AuthenticatedUser me,
                                 @PathVariable Integer budgetId,
                                 @Valid @RequestBody BudgetRequest request) {
        return budgetService.update(me.userId(), budgetId, request);
    }

    @DeleteMapping("/{budgetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser me,
                       @PathVariable Integer budgetId) {
        budgetService.delete(me.userId(), budgetId);
    }
}

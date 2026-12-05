package com.expensetracker.service;

import com.expensetracker.dto.LoanPaymentRequest;
import com.expensetracker.dto.LoanRequest;
import com.expensetracker.dto.LoanResponse;
import com.expensetracker.entity.Loan;
import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.repository.LoanRepository;
import com.expensetracker.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {

    private final LoanRepository loans;
    private final UserRepository users;
    private final ActivityLogService activityLogs;

    public LoanService(LoanRepository loans, UserRepository users) {
        this(loans, users, null);
    }

    @Autowired
    public LoanService(LoanRepository loans, UserRepository users,
                       ActivityLogService activityLogs) {
        this.loans = loans;
        this.users = users;
        this.activityLogs = activityLogs;
    }

    @Transactional(readOnly = true)
    public List<LoanResponse> list(Integer userId) {
        return loans.findOwnedLoansOrdered(userId).stream()
                .map(LoanService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LoanResponse get(Integer userId, Integer loanId) {
        return toResponse(findOwnedLoan(userId, loanId));
    }

    @Transactional
    public LoanResponse create(Integer userId, LoanRequest request) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));
        Loan loan = new Loan();
        loan.setUser(user);
        loan.setPersonName(request.personName().trim());
        loan.setLoanType(request.loanType());
        loan.setAmount(request.amount());
        loan.setAmountPaid(BigDecimal.ZERO);
        loan.setDueDate(request.dueDate());
        loan.setColor(request.color());
        Loan saved = loans.saveAndFlush(loan);
        recordActivity(userId, ActivityAction.added,
                "Added loan for " + saved.getPersonName());
        return toResponse(saved);
    }

    @Transactional
    public LoanResponse update(Integer userId, Integer loanId, LoanRequest request) {
        Loan loan = findOwnedLoan(userId, loanId);
        if (request.amount().compareTo(loan.getAmountPaid()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Loan amount cannot be less than the amount already paid.",
                    Map.of("amount", "Enter an amount at or above the amount already paid."));
        }
        loan.setPersonName(request.personName().trim());
        loan.setLoanType(request.loanType());
        loan.setAmount(request.amount());
        loan.setDueDate(request.dueDate());
        loan.setColor(request.color());
        Loan saved = loans.saveAndFlush(loan);
        recordActivity(userId, ActivityAction.updated,
                "Updated loan for " + saved.getPersonName());
        return toResponse(saved);
    }

    @Transactional
    public LoanResponse recordPayment(Integer userId, Integer loanId, LoanPaymentRequest request) {
        Loan loan = findOwnedLoan(userId, loanId);
        BigDecimal remaining = loan.getAmount().subtract(loan.getAmountPaid());
        if (request.amount().compareTo(remaining) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Payment cannot exceed the remaining balance.",
                    Map.of("amount", "Enter an amount up to " + remaining + "."));
        }
        loan.setAmountPaid(loan.getAmountPaid().add(request.amount()));
        Loan saved = loans.saveAndFlush(loan);
        recordActivity(userId, ActivityAction.updated,
                "Recorded payment for " + saved.getPersonName());
        return toResponse(saved);
    }

    @Transactional
    public void delete(Integer userId, Integer loanId) {
        Loan loan = findOwnedLoan(userId, loanId);
        loans.delete(loan);
        recordActivity(userId, ActivityAction.deleted,
                "Deleted loan for " + loan.getPersonName());
    }

    private Loan findOwnedLoan(Integer userId, Integer loanId) {
        return loans.findByLoanIdAndUser_UserId(loanId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Loan not found."));
    }

    private static LoanResponse toResponse(Loan loan) {
        BigDecimal remaining = loan.getAmount().subtract(loan.getAmountPaid());
        BigDecimal percentPaid = loan.getAmountPaid().multiply(BigDecimal.valueOf(100))
                .divide(loan.getAmount(), 1, RoundingMode.HALF_UP);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Long daysToDue = loan.getDueDate() == null
                ? null
                : ChronoUnit.DAYS.between(today, loan.getDueDate());
        String status;
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            status = "Settled";
        } else if (loan.getDueDate() != null && loan.getDueDate().isBefore(today)) {
            status = "Overdue";
        } else if (daysToDue != null && daysToDue <= 7) {
            status = "Due soon";
        } else {
            status = "Active";
        }

        return new LoanResponse(
                loan.getLoanId(),
                loan.getPersonName(),
                loan.getLoanType(),
                loan.getAmount(),
                loan.getAmountPaid(),
                remaining,
                percentPaid,
                loan.getDueDate(),
                daysToDue,
                status,
                loan.getColor());
    }

    private void recordActivity(Integer userId, ActivityAction action, String description) {
        if (activityLogs != null) {
            activityLogs.record(userId, action, ActivityEntityType.loan, description);
        }
    }
}

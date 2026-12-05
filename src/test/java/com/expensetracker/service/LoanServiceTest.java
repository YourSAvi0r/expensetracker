package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.LoanPaymentRequest;
import com.expensetracker.dto.LoanRequest;
import com.expensetracker.dto.LoanResponse;
import com.expensetracker.entity.Loan;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.LoanType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.LoanRepository;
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
class LoanServiceTest {

    @Mock
    private LoanRepository loans;
    @Mock
    private UserRepository users;

    private LoanService service;

    @BeforeEach
    void setUp() {
        service = new LoanService(loans, users);
    }

    @Test
    void createsLoanWithZeroPaid() {
        User user = new User();
        user.setUserId(7);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(loans.saveAndFlush(any(Loan.class))).thenAnswer(invocation -> {
            Loan loan = invocation.getArgument(0);
            loan.setLoanId(20);
            return loan;
        });

        LoanResponse response = service.create(7, new LoanRequest(
                "  Rahul  ", LoanType.borrowed, new BigDecimal("1000.00"),
                LocalDate.now().plusDays(10), "#AABBCC"));

        assertEquals("Rahul", response.personName());
        assertEquals(BigDecimal.ZERO, response.amountPaid());
        assertEquals(new BigDecimal("0.0"), response.percentPaid());
    }

    @Test
    void recordsPaymentAndMarksLoanSettled() {
        Loan loan = loanForPayment();
        when(loans.findByLoanIdAndUser_UserId(20, 7)).thenReturn(Optional.of(loan));
        when(loans.saveAndFlush(loan)).thenReturn(loan);

        LoanResponse response = service.recordPayment(
                7, 20, new LoanPaymentRequest(new BigDecimal("400.00")));

        assertEquals(new BigDecimal("1000.00"), response.amountPaid());
        assertEquals(new BigDecimal("0.00"), response.amountRemaining());
        assertEquals("Settled", response.status());
    }

    @Test
    void rejectsPaymentAboveRemainingBalance() {
        Loan loan = loanForPayment();
        when(loans.findByLoanIdAndUser_UserId(20, 7)).thenReturn(Optional.of(loan));

        ApiException error = assertThrows(ApiException.class, () -> service.recordPayment(
                7, 20, new LoanPaymentRequest(new BigDecimal("700.00"))));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(loans, never()).saveAndFlush(any(Loan.class));
    }

    @Test
    void rejectsUpdateBelowPaidAmount() {
        Loan loan = loanForPayment();
        when(loans.findByLoanIdAndUser_UserId(20, 7)).thenReturn(Optional.of(loan));

        ApiException error = assertThrows(ApiException.class, () -> service.update(
                7, 20, new LoanRequest("Rahul", LoanType.borrowed, new BigDecimal("500.00"),
                        null, "#AABBCC")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(loans, never()).saveAndFlush(any(Loan.class));
    }

    @Test
    void hidesAnotherUsersLoan() {
        when(loans.findByLoanIdAndUser_UserId(20, 7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.get(7, 20));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        verify(loans, never()).delete(any(Loan.class));
    }

    private Loan loanForPayment() {
        Loan loan = new Loan();
        loan.setLoanId(20);
        loan.setPersonName("Rahul");
        loan.setLoanType(LoanType.borrowed);
        loan.setAmount(new BigDecimal("1000.00"));
        loan.setAmountPaid(new BigDecimal("600.00"));
        loan.setDueDate(LocalDate.now().plusDays(5));
        loan.setColor("#AABBCC");
        return loan;
    }
}

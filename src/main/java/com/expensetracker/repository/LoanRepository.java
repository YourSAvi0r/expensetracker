package com.expensetracker.repository;

import com.expensetracker.entity.Loan;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoanRepository extends JpaRepository<Loan, Integer> {

    Optional<Loan> findByLoanIdAndUser_UserId(Integer loanId, Integer userId);

    @Query("""
            select l from Loan l
            where l.user.userId = :userId
            order by case when l.amountPaid >= l.amount then 1 else 0 end,
                     l.dueDate asc, l.personName asc
            """)
    List<Loan> findOwnedLoansOrdered(@Param("userId") Integer userId);
}

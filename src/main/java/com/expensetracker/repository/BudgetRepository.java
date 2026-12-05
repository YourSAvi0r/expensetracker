package com.expensetracker.repository;

import com.expensetracker.entity.Budget;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for budgets and category usage checks. */
public interface BudgetRepository extends JpaRepository<Budget, Integer> {

    boolean existsByCategory_CategoryId(Integer categoryId);

    Optional<Budget> findByBudgetIdAndCategory_User_UserId(Integer budgetId, Integer userId);

    Optional<Budget> findByCategory_CategoryIdAndMonthYear(Integer categoryId, String monthYear);

    @EntityGraph(attributePaths = "category")
    List<Budget> findAllByCategory_User_UserIdOrderByMonthYearDescCategory_CategoryNameAsc(Integer userId);

    @EntityGraph(attributePaths = "category")
    List<Budget> findAllByCategory_User_UserIdAndMonthYearOrderByCategory_CategoryNameAsc(
            Integer userId, String monthYear);
}

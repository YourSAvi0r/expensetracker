package com.expensetracker.repository;

import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.enums.EntryType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for user-owned transactions and category usage checks. */
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    long countByCategory_CategoryId(Integer categoryId);

    Optional<Transaction> findByTransactionIdAndUser_UserId(Long transactionId, Integer userId);

    /** The category is loaded in the same query (was one extra query per category). */
    @EntityGraph(attributePaths = "category")
    List<Transaction> findAllByUser_UserIdOrderByTxnDateDescTransactionIdDesc(Integer userId);

    /** Number of transactions per category of a user, in one query: [categoryId, count]. */
    @Query("""
            select t.category.categoryId, count(t)
            from Transaction t
            where t.user.userId = :userId
            group by t.category.categoryId
            """)
    List<Object[]> countPerCategory(@Param("userId") Integer userId);

    /** Expense per category for one month, in one query: [categoryId, sum]. Used by the budgets list. */
    @Query("""
            select t.category.categoryId, sum(t.amount)
            from Transaction t
            where t.user.userId = :userId
              and t.type = :type
              and t.txnDate >= :dateFrom
              and t.txnDate < :dateAfter
            group by t.category.categoryId
            """)
    List<Object[]> sumPerCategoryBetween(
            @Param("userId") Integer userId,
            @Param("type") EntryType type,
            @Param("dateFrom") LocalDate dateFrom,
            @Param("dateAfter") LocalDate dateAfter);

    @Query("""
            select t from Transaction t
            join fetch t.category
            where t.user.userId = :userId
              and (:type is null or t.type = :type)
              and (:categoryId is null or t.category.categoryId = :categoryId)
              and (:dateFrom is null or t.txnDate >= :dateFrom)
              and (:dateTo is null or t.txnDate <= :dateTo)
              and (:search is null
                   or lower(t.note) like :search
                   or lower(t.category.categoryName) like :search
                   or lower(t.paymentMode) like :search)
            order by t.txnDate desc, t.transactionId desc
            """)
    List<Transaction> search(
            @Param("userId") Integer userId,
            @Param("type") EntryType type,
            @Param("categoryId") Integer categoryId,
            @Param("dateFrom") LocalDate dateFrom,
            @Param("dateTo") LocalDate dateTo,
            @Param("search") String search);

    @Query("""
            select coalesce(sum(t.amount), 0)
            from Transaction t
            where t.user.userId = :userId
              and t.category.categoryId = :categoryId
              and t.type = :type
              and t.txnDate >= :dateFrom
              and t.txnDate < :dateAfter
            """)
    BigDecimal sumByCategoryAndMonth(
            @Param("userId") Integer userId,
            @Param("categoryId") Integer categoryId,
            @Param("type") EntryType type,
            @Param("dateFrom") LocalDate dateFrom,
            @Param("dateAfter") LocalDate dateAfter);

    @Modifying
    @Query("delete from Transaction t where t.user.userId = :userId")
    int deleteByUserId(@Param("userId") Integer userId);
}

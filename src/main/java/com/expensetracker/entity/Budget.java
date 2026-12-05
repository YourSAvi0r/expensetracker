package com.expensetracker.entity;

import com.expensetracker.entity.enums.EntryType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Table budgets: monthly limit per EXPENSE category. There is no user_id column (as in the synopsis):
 * the owner is category -> user. category_type is always Expense; MySQL rejects Income categories.
 */
@Entity
@Table(name = "budgets")
@Getter @Setter @NoArgsConstructor
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "budget_id")
    private Integer budgetId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false, updatable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(name = "category_type", nullable = false, columnDefinition = "enum('Income','Expense')")
    private EntryType categoryType = EntryType.Expense;

    @JdbcTypeCode(SqlTypes.CHAR)                                 // 'YYYY-MM'
    @Column(name = "month_year", nullable = false, length = 7)
    private String monthYear;

    @Column(name = "limit_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal limitAmount;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;
}

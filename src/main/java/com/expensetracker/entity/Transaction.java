package com.expensetracker.entity;

import com.expensetracker.entity.enums.EntryType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Table transactions: every income / expense entry.
 *
 * COMPOSITE FOREIGN KEY: in MySQL, (category_id, user_id, type) must match a row of categories, so a
 * transaction can only use a category of the SAME user and the SAME type. JPA cannot express that key
 * cleanly, so we map the two real relationships (user, category) plus the type column, and MySQL
 * rejects any mismatch. The service layer will also check it first to return a friendly message.
 * (IDE tip: import com.expensetracker.entity.Transaction, not org.hibernate.Transaction.)
 */
@Entity
@Table(name = "transactions")
@Getter @Setter @NoArgsConstructor
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "transaction_id")
    private Long transactionId;                                  // BIGINT UNSIGNED

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, columnDefinition = "enum('Income','Expense')")
    private EntryType type;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;                                   // DECIMAL(10,2), must be > 0 (CHECK)

    @Column(name = "txn_date", nullable = false)
    private LocalDate txnDate;

    @Column(name = "payment_mode", nullable = false, length = 30)
    private String paymentMode = "Cash";

    @Column(name = "note", nullable = false)
    private String note = "";

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;
}

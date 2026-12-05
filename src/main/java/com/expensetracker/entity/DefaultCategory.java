package com.expensetracker.entity;

import com.expensetracker.entity.enums.EntryType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Table default_categories: the 7 template categories copied to every new user. Read-only for the app. */
@Entity
@Immutable
@Table(name = "default_categories")
@Getter @Setter @NoArgsConstructor
public class DefaultCategory {

    @Id
    @JdbcTypeCode(SqlTypes.TINYINT)                              // TINYINT UNSIGNED, not auto-increment
    @Column(name = "default_id")
    private Integer defaultId;

    @Column(name = "category_name", nullable = false, length = 50)
    private String categoryName;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, columnDefinition = "enum('Income','Expense')")
    private EntryType type;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "color", nullable = false, length = 7)
    private String color;
}

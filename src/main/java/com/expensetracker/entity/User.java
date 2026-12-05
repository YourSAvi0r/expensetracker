package com.expensetracker.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Table users: the login identity. Never return this entity from an API (it holds the password hash). */
@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)          // AUTO_INCREMENT
    @Column(name = "user_id")
    private Integer userId;                                      // INT UNSIGNED

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "username", nullable = false, length = 50)    // stored lower-case
    private String username;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "password_salt", length = 64)                 // NULL for bcrypt (salt is inside the hash)
    private String passwordSalt;

    @Column(name = "password_algo", nullable = false, length = 20)
    private String passwordAlgo = "bcrypt";                      // new accounts use bcrypt

    @JdbcTypeCode(SqlTypes.TINYINT)                              // TINYINT UNSIGNED
    @Column(name = "failed_login_count", nullable = false)
    private Integer failedLoginCount = 0;

    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    // Filled by MySQL (DEFAULT CURRENT_TIMESTAMP ... ON UPDATE). Hibernate only reads them.
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;
}

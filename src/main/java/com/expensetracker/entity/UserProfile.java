package com.expensetracker.entity;

import com.expensetracker.entity.enums.MenuStyle;
import com.expensetracker.entity.enums.ThemeMode;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/**
 * Table user_profiles: 1:1 with users. The primary key IS the user id (@MapsId), exactly like the
 * schema (user_id is both PRIMARY KEY and FOREIGN KEY). Create one row right after registration.
 * @DynamicUpdate: only changed columns are written.
 * The profile_photo column is mapped separately by ProfilePhoto, so loading settings never loads the photo.
 */
@Entity
@Table(name = "user_profiles")
@DynamicUpdate
@Getter @Setter @NoArgsConstructor
public class UserProfile {

    @Id
    @Column(name = "user_id")
    private Integer userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "min_balance", nullable = false, precision = 10, scale = 2)
    private BigDecimal minBalance = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "theme", nullable = false, columnDefinition = "enum('light','dark')")
    private ThemeMode theme = ThemeMode.light;

    @Enumerated(EnumType.STRING)
    @Column(name = "menu_style", nullable = false, columnDefinition = "enum('full','mini')")
    private MenuStyle menuStyle = MenuStyle.full;

    @Column(name = "menu_show_desc", nullable = false)
    private Boolean menuShowDesc = true;

    /** JSON text such as ["loan","notes"]. Kept as a String; services convert it with Jackson when needed. */
    @Column(name = "menu_hidden", columnDefinition = "json")
    private String menuHidden;

    @Column(name = "menu_order", columnDefinition = "json")
    private String menuOrder;

    @Column(name = "notifications_read_at")
    private LocalDateTime notificationsReadAt;

    @Column(name = "read_alerts", columnDefinition = "json")
    private String readAlerts;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;
}

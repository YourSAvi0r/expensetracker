package com.expensetracker.entity;

import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Table activity_log: feed behind the "Activities" panel and the bell. Alerts are computed, not stored. */
@Entity
@Table(name = "activity_log")
@Getter @Setter @NoArgsConstructor
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "activity_id")
    private Long activityId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, columnDefinition = "enum('added','updated','deleted')")
    private ActivityAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "entity_type", nullable = false,
            columnDefinition = "enum('transaction','category','budget','loan','note')")
    private ActivityEntityType entityType;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "created_at", insertable = false, updatable = false)   // DATETIME(3)
    private LocalDateTime createdAt;
}

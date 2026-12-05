package com.expensetracker.dto;

import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import java.time.LocalDateTime;

public record ActivityResponse(
        Long activityId,
        ActivityAction action,
        ActivityEntityType entityType,
        String description,
        LocalDateTime createdAt) {
}

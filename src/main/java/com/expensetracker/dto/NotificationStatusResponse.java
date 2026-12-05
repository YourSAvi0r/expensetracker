package com.expensetracker.dto;

import java.time.LocalDateTime;
import java.util.List;

public record NotificationStatusResponse(
        long unreadCount,
        LocalDateTime notificationsReadAt,
        List<ActivityResponse> recent,
        List<String> readAlerts) {
}

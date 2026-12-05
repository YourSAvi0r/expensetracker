package com.expensetracker.service;

import com.expensetracker.dto.ActivityResponse;
import com.expensetracker.dto.NotificationStatusResponse;
import com.expensetracker.entity.ActivityLog;
import com.expensetracker.entity.UserProfile;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.ActivityLogRepository;
import com.expensetracker.repository.UserProfileRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityService {

    private final ActivityLogRepository activities;
    private final UserProfileRepository profiles;
    private final ObjectMapper objectMapper;

    public ActivityService(ActivityLogRepository activities, UserProfileRepository profiles,
                           ObjectMapper objectMapper) {
        this.activities = activities;
        this.profiles = profiles;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ActivityResponse> list30Days(Integer userId) {
        LocalDateTime cutoff = activities.currentTimestamp().minusDays(30);
        return activities.findAllByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, cutoff).stream()
                .map(ActivityService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ActivityResponse> recent7Days(Integer userId) {
        LocalDateTime cutoff = activities.currentTimestamp().minusDays(7);
        return activities.findAllByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, cutoff).stream()
                .map(ActivityService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public NotificationStatusResponse notifications(Integer userId) {
        UserProfile profile = profiles.findById(userId).orElse(null);
        LocalDateTime readAt = profile == null ? null : profile.getNotificationsReadAt();
        LocalDateTime cutoff = activities.currentTimestamp().minusDays(1);
        List<ActivityResponse> recent = activities
                .findTop10ByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(userId, cutoff)
                .stream()
                .map(ActivityService::toResponse)
                .toList();
        LocalDateTime unreadAfter = readAt == null || readAt.isBefore(cutoff) ? cutoff : readAt;
        long unread = Math.min(10,
                activities.countByUser_UserIdAndCreatedAtAfter(userId, unreadAfter));
        return new NotificationStatusResponse(unread, readAt, recent,
                profile == null ? List.of() : parseReadAlerts(profile.getReadAlerts()));
    }

    @Transactional
    public NotificationStatusResponse markRead(Integer userId, List<String> readAlerts) {
        LocalDateTime now = activities.currentTimestamp();
        UserProfile profile = profiles.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "Please log in to continue."));
        profile.setNotificationsReadAt(now);
        profile.setReadAlerts(writeReadAlerts(readAlerts));
        profiles.save(profile);
        return notifications(userId);
    }

    private List<String> parseReadAlerts(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (tools.jackson.core.JacksonException ex) {
            throw new IllegalStateException("Stored notification read state is invalid.", ex);
        }
    }

    private String writeReadAlerts(List<String> readAlerts) {
        List<String> normalized = readAlerts == null ? List.of() : readAlerts.stream()
                .filter(alert -> alert != null && !alert.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (tools.jackson.core.JacksonException ex) {
            throw new IllegalStateException("Notification read state could not be saved.", ex);
        }
    }

    private static ActivityResponse toResponse(ActivityLog activity) {
        return new ActivityResponse(
                activity.getActivityId(),
                activity.getAction(),
                activity.getEntityType(),
                activity.getDescription(),
                activity.getCreatedAt());
    }
}

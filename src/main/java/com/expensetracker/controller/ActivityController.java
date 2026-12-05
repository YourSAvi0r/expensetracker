package com.expensetracker.controller;

import com.expensetracker.dto.ActivityResponse;
import com.expensetracker.dto.MarkNotificationsReadRequest;
import com.expensetracker.dto.NotificationStatusResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.ActivityService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/activity")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public List<ActivityResponse> list(@AuthenticationPrincipal AuthenticatedUser me) {
        return activityService.list30Days(me.userId());
    }

    @GetMapping("/recent")
    public List<ActivityResponse> recent(@AuthenticationPrincipal AuthenticatedUser me) {
        return activityService.recent7Days(me.userId());
    }

    @GetMapping("/notifications")
    public NotificationStatusResponse notifications(@AuthenticationPrincipal AuthenticatedUser me) {
        return activityService.notifications(me.userId());
    }

    @PostMapping("/notifications/read")
    public NotificationStatusResponse markRead(
            @AuthenticationPrincipal AuthenticatedUser me,
            @Valid @RequestBody(required = false) MarkNotificationsReadRequest request) {
        return activityService.markRead(me.userId(),
                request == null ? List.of() : request.readAlerts());
    }
}

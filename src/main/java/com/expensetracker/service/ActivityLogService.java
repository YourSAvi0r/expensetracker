package com.expensetracker.service;

import com.expensetracker.entity.ActivityLog;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.repository.ActivityLogRepository;
import com.expensetracker.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityLogService {

    private final ActivityLogRepository activities;
    private final UserRepository users;

    public ActivityLogService(ActivityLogRepository activities, UserRepository users) {
        this.activities = activities;
        this.users = users;
    }

    @Transactional
    public void record(Integer userId, ActivityAction action,
                       ActivityEntityType entityType, String description) {
        User user = users.findById(userId).orElse(null);
        if (user == null) {
            return;
        }
        ActivityLog activity = new ActivityLog();
        activity.setUser(user);
        activity.setAction(action);
        activity.setEntityType(entityType);
        activity.setDescription(description);
        activities.save(activity);
    }
}

package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.NotificationStatusResponse;
import com.expensetracker.entity.UserProfile;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.ActivityLogRepository;
import com.expensetracker.repository.UserProfileRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {

    @Mock
    private ActivityLogRepository activities;
    @Mock
    private UserProfileRepository profiles;

    private ActivityService service;

    @BeforeEach
    void setUp() {
        service = new ActivityService(activities, profiles, new ObjectMapper());
    }

    @Test
    void marksNotificationsRead() {
        UserProfile profile = new UserProfile();
        when(activities.currentTimestamp()).thenReturn(LocalDateTime.of(2026, 11, 28, 12, 0));
        when(profiles.findById(7)).thenReturn(Optional.of(profile));
        when(activities.countByUser_UserIdAndCreatedAtAfter(
                org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(activities.findTop10ByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        NotificationStatusResponse response = service.markRead(7, List.of("Budget warning"));

        assertEquals(0L, response.unreadCount());
        assertEquals(profile.getNotificationsReadAt(), response.notificationsReadAt());
        assertEquals("[\"Budget warning\"]", profile.getReadAlerts());
        assertEquals(List.of("Budget warning"), response.readAlerts());
    }

    @Test
    void rejectsMarkReadWithoutProfile() {
        when(profiles.findById(7)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.markRead(7, List.of()));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
    }

    @Test
    void returnsRecentListForUser() {
        when(activities.currentTimestamp()).thenReturn(LocalDateTime.of(2026, 11, 28, 12, 0));
        when(activities.findAllByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        assertEquals(0, service.recent7Days(7).size());
    }

    @Test
    void notificationBoxUsesOnlyOneDayAndCapsUnreadCountAtTen() {
        LocalDateTime databaseNow = LocalDateTime.of(2026, 11, 28, 12, 0);
        when(activities.currentTimestamp()).thenReturn(databaseNow);
        when(profiles.findById(7)).thenReturn(Optional.empty());
        when(activities.findTop10ByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(activities.countByUser_UserIdAndCreatedAtAfter(
                org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(17L);
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);

        NotificationStatusResponse response = service.notifications(7);

        verify(activities).findTop10ByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(7), cutoff.capture());
        assertEquals(databaseNow.minusDays(1), cutoff.getValue());
        assertEquals(10L, response.unreadCount());
        assertEquals(List.of(), response.readAlerts());
    }
}

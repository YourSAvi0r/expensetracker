package com.expensetracker.repository;

import com.expensetracker.entity.ActivityLog;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    @Query(value = "SELECT CURRENT_TIMESTAMP(3)", nativeQuery = true)
    LocalDateTime currentTimestamp();

    List<ActivityLog> findAllByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
            Integer userId, LocalDateTime after);

    List<ActivityLog> findTop10ByUser_UserIdAndCreatedAtAfterOrderByCreatedAtDesc(
            Integer userId, LocalDateTime after);

    long countByUser_UserIdAndCreatedAtAfter(Integer userId, LocalDateTime after);
}

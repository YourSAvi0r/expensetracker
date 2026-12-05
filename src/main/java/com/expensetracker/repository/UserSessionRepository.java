package com.expensetracker.repository;

import com.expensetracker.entity.UserSession;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** user_sessions. The tokenHash arguments are SHA-256 hashes, never the real cookie value. */
public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    /** The session for this token, only if it has not expired. "join fetch" loads the user in the same query. */
    @Query("select s from UserSession s join fetch s.user where s.tokenHash = :tokenHash and s.expiresAt > :now")
    Optional<UserSession> findValid(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);

    /** Logout: delete exactly one session. */
    @Modifying
    @Query("delete from UserSession s where s.tokenHash = :tokenHash")
    int deleteByTokenHash(@Param("tokenHash") String tokenHash);

    /** Housekeeping: remove sessions that can never be used again. */
    @Modifying
    @Query("delete from UserSession s where s.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);

    /** Remember when the session was last used. */
    @Modifying
    @Query("update UserSession s set s.lastUsedAt = :now where s.sessionId = :sessionId")
    int touch(@Param("sessionId") Long sessionId, @Param("now") LocalDateTime now);

    /** "Remember me" sessions stay valid while they are used: push the expiry out again. */
    @Modifying
    @Query("update UserSession s set s.expiresAt = :expiresAt where s.sessionId = :sessionId and s.rememberMe = true")
    int extend(@Param("sessionId") Long sessionId, @Param("expiresAt") LocalDateTime expiresAt);

    @Modifying
    @Query("delete from UserSession s where s.user.userId = :userId")
    int deleteByUserId(@Param("userId") Integer userId);
}

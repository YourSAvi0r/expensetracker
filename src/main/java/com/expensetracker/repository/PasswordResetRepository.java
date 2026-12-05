package com.expensetracker.repository;

import com.expensetracker.entity.PasswordReset;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, Long> {

    List<PasswordReset> findAllByUser_UserIdAndUsedAtIsNull(Integer userId);

    /** The newest reset of a user that is still unused (the only one that can be valid). */
    Optional<PasswordReset> findFirstByUser_UserIdAndUsedAtIsNullOrderByResetIdDesc(Integer userId);

    /** The newest reset of a user, used or not: decides whether a new code may be sent yet. */
    Optional<PasswordReset> findFirstByUser_UserIdOrderByResetIdDesc(Integer userId);
}

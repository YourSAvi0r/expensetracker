package com.expensetracker.repository;

import com.expensetracker.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;

/** user_profiles: the primary key is the user id (one profile per user). */
public interface UserProfileRepository extends JpaRepository<UserProfile, Integer> {
}

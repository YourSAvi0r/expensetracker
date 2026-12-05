package com.expensetracker.repository;

import com.expensetracker.entity.User;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Database access for the users table. Spring Data writes the SQL: you only declare the methods.
 * Username and e-mail comparisons are case-insensitive because the table uses a *_ci collation.
 */
public interface UserRepository extends JpaRepository<User, Integer> {

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    java.util.Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndUserIdNot(String email, Integer userId);

    /** The website's single login box: the text may be a username or an e-mail address. */
    @Query("select u from User u where u.username = :identifier or u.email = :identifier")
    List<User> findByIdentifier(@Param("identifier") String identifier);
}

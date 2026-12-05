package com.expensetracker.repository;

import com.expensetracker.entity.Category;
import com.expensetracker.entity.enums.EntryType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for user-owned categories. */
public interface CategoryRepository extends JpaRepository<Category, Integer> {

    List<Category> findAllByUser_UserIdOrderByTypeAscCategoryNameAsc(Integer userId);

    Optional<Category> findByCategoryIdAndUser_UserId(Integer categoryId, Integer userId);

    boolean existsByUser_UserIdAndTypeAndCategoryNameIgnoreCase(
            Integer userId, EntryType type, String categoryName);

    boolean existsByUser_UserIdAndTypeAndCategoryNameIgnoreCaseAndCategoryIdNot(
            Integer userId, EntryType type, String categoryName, Integer categoryId);

    java.util.Optional<Category> findByUser_UserIdAndTypeAndCategoryNameIgnoreCase(
            Integer userId, EntryType type, String categoryName);
}

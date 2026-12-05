package com.expensetracker.repository;

import com.expensetracker.entity.DefaultCategory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** default_categories: the template (Salary, Freelance, Food, Travel, Rent, Shopping, Bills). */
public interface DefaultCategoryRepository extends JpaRepository<DefaultCategory, Integer> {

    List<DefaultCategory> findAllByOrderByDefaultIdAsc();
}

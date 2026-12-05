package com.expensetracker.service;

import com.expensetracker.dto.CategoryRequest;
import com.expensetracker.dto.CategoryResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.BudgetRepository;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final TransactionRepository transactions;
    private final BudgetRepository budgets;
    private final UserRepository users;
    private final ActivityLogService activityLogs;

    public CategoryService(CategoryRepository categories, TransactionRepository transactions,
                           BudgetRepository budgets, UserRepository users) {
        this(categories, transactions, budgets, users, null);
    }

    @Autowired
    public CategoryService(CategoryRepository categories, TransactionRepository transactions,
                           BudgetRepository budgets, UserRepository users,
                           ActivityLogService activityLogs) {
        this.categories = categories;
        this.transactions = transactions;
        this.budgets = budgets;
        this.users = users;
        this.activityLogs = activityLogs;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(Integer userId) {
        // Transaction counts for every category in ONE grouped query (was one count query per category).
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : transactions.countPerCategory(userId)) {
            counts.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
        }
        return categories.findAllByUser_UserIdOrderByTypeAscCategoryNameAsc(userId).stream()
                .map(category -> toResponse(category, counts.getOrDefault(category.getCategoryId(), 0L)))
                .toList();
    }

    @Transactional
    public CategoryResponse create(Integer userId, CategoryRequest request) {
        String name = request.categoryName().trim();
        rejectDuplicateName(userId, request, name, null);

        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));
        Category category = new Category();
        category.setUser(user);
        category.setCategoryName(name);
        category.setType(request.type());
        category.setColor(request.color());

        Category saved = categories.saveAndFlush(category);
        recordActivity(userId, ActivityAction.added, "Added category " + saved.getCategoryName());
        return toResponse(saved);
    }

    @Transactional
    public CategoryResponse update(Integer userId, Integer categoryId, CategoryRequest request) {
        Category category = findOwnedCategory(userId, categoryId);
        String name = request.categoryName().trim();
        rejectDuplicateName(userId, request, name, categoryId);

        if (category.getType() != request.type()
                && (transactions.countByCategory_CategoryId(categoryId) > 0
                || budgets.existsByCategory_CategoryId(categoryId))) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A category with transactions or budgets cannot change its type.");
        }

        category.setCategoryName(name);
        category.setType(request.type());
        category.setColor(request.color());
        Category saved = categories.saveAndFlush(category);
        recordActivity(userId, ActivityAction.updated, "Updated category " + saved.getCategoryName());
        return toResponse(saved);
    }

    @Transactional
    public void delete(Integer userId, Integer categoryId) {
        Category category = findOwnedCategory(userId, categoryId);
        if (transactions.countByCategory_CategoryId(categoryId) > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "This category has transactions and cannot be deleted.");
        }

        // MySQL's ON DELETE CASCADE removes this category's budgets, as specified by the schema.
        categories.delete(category);
        recordActivity(userId, ActivityAction.deleted, "Deleted category " + category.getCategoryName());
    }

    private Category findOwnedCategory(Integer userId, Integer categoryId) {
        return categories.findByCategoryIdAndUser_UserId(categoryId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found."));
    }

    private void rejectDuplicateName(Integer userId, CategoryRequest request, String name, Integer categoryId) {
        boolean duplicate = categoryId == null
                ? categories.existsByUser_UserIdAndTypeAndCategoryNameIgnoreCase(
                        userId, request.type(), name)
                : categories.existsByUser_UserIdAndTypeAndCategoryNameIgnoreCaseAndCategoryIdNot(
                        userId, request.type(), name, categoryId);
        if (duplicate) {
            throw new ApiException(HttpStatus.CONFLICT, "That category name already exists for this type.",
                    Map.of("categoryName", "Choose a different name."));
        }
    }

    private CategoryResponse toResponse(Category category) {
        return toResponse(category, transactions.countByCategory_CategoryId(category.getCategoryId()));
    }

    private static CategoryResponse toResponse(Category category, long transactionCount) {
        return new CategoryResponse(
                category.getCategoryId(),
                category.getCategoryName(),
                category.getType(),
                category.getColor(),
                transactionCount);
    }

    private void recordActivity(Integer userId, ActivityAction action, String description) {
        if (activityLogs != null) {
            activityLogs.record(userId, action, ActivityEntityType.category, description);
        }
    }
}

package com.expensetracker.service;

import com.expensetracker.dto.TransactionRequest;
import com.expensetracker.dto.TransactionResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final UserRepository users;
    private final ActivityLogService activityLogs;

    public TransactionService(TransactionRepository transactions, CategoryRepository categories,
                              UserRepository users) {
        this(transactions, categories, users, null);
    }

    @Autowired
    public TransactionService(TransactionRepository transactions, CategoryRepository categories,
                              UserRepository users, ActivityLogService activityLogs) {
        this.transactions = transactions;
        this.categories = categories;
        this.users = users;
        this.activityLogs = activityLogs;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> list(Integer userId) {
        return transactions.findAllByUser_UserIdOrderByTxnDateDescTransactionIdDesc(userId).stream()
                .map(TransactionService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> search(Integer userId, EntryType type, Integer categoryId,
                                           LocalDate dateFrom, LocalDate dateTo, String search) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The from date cannot be after the to date.",
                    Map.of("dateFrom", "Choose a date before or equal to the to date."));
        }

        String searchPattern = search == null || search.trim().isEmpty()
                ? null
                : "%" + search.trim().toLowerCase() + "%";
        return transactions.search(userId, type, categoryId, dateFrom, dateTo, searchPattern).stream()
                .map(TransactionService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(Integer userId, Long transactionId) {
        return toResponse(findOwnedTransaction(userId, transactionId));
    }

    @Transactional
    public TransactionResponse create(Integer userId, TransactionRequest request) {
        Category category = findOwnedCategory(userId, request.categoryId());
        validateCategoryType(category, request.type());
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));

        Transaction transaction = new Transaction();
        transaction.setUser(user);
        transaction.setCategory(category);
        transaction.setType(request.type());
        transaction.setAmount(request.amount());
        transaction.setTxnDate(request.txnDate());
        transaction.setPaymentMode(request.paymentMode().trim());
        transaction.setNote(request.note().trim());

        Transaction saved = transactions.saveAndFlush(transaction);
        recordActivity(userId, ActivityAction.added,
                "Added " + saved.getType().name().toLowerCase() + " " + saved.getAmount());
        return toResponse(saved);
    }

    @Transactional
    public TransactionResponse update(Integer userId, Long transactionId, TransactionRequest request) {
        Transaction transaction = findOwnedTransaction(userId, transactionId);
        Category category = findOwnedCategory(userId, request.categoryId());
        validateCategoryType(category, request.type());

        transaction.setCategory(category);
        transaction.setType(request.type());
        transaction.setAmount(request.amount());
        transaction.setTxnDate(request.txnDate());
        transaction.setPaymentMode(request.paymentMode().trim());
        transaction.setNote(request.note().trim());
        Transaction saved = transactions.saveAndFlush(transaction);
        recordActivity(userId, ActivityAction.updated,
                "Updated " + saved.getType().name().toLowerCase() + " " + saved.getAmount());
        return toResponse(saved);
    }

    @Transactional
    public void delete(Integer userId, Long transactionId) {
        Transaction transaction = findOwnedTransaction(userId, transactionId);
        transactions.delete(transaction);
        recordActivity(userId, ActivityAction.deleted,
                "Deleted " + transaction.getType().name().toLowerCase() + " " + transaction.getAmount());
    }

    private Transaction findOwnedTransaction(Integer userId, Long transactionId) {
        return transactions.findByTransactionIdAndUser_UserId(transactionId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Transaction not found."));
    }

    private Category findOwnedCategory(Integer userId, Integer categoryId) {
        return categories.findByCategoryIdAndUser_UserId(categoryId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Choose a category that belongs to you."));
    }

    private void validateCategoryType(Category category, EntryType type) {
        if (category.getType() != type) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The category type and transaction type must match.",
                    Map.of("categoryId", "Choose a category of the selected transaction type."));
        }
    }

    private static TransactionResponse toResponse(Transaction transaction) {
        Category category = transaction.getCategory();
        return new TransactionResponse(
                transaction.getTransactionId(),
                transaction.getType(),
                category.getCategoryId(),
                category.getCategoryName(),
                category.getColor(),
                transaction.getAmount(),
                transaction.getTxnDate(),
                transaction.getPaymentMode(),
                transaction.getNote());
    }

    private void recordActivity(Integer userId, ActivityAction action, String description) {
        if (activityLogs != null) {
            activityLogs.record(userId, action, ActivityEntityType.transaction, description);
        }
    }
}

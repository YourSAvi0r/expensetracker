package com.expensetracker.service;

import com.expensetracker.dto.CategoryRequest;
import com.expensetracker.dto.CsvImportResponse;
import com.expensetracker.dto.TransactionRequest;
import com.expensetracker.dto.TransactionResponse;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.CategoryRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CsvService {

    private static final String HEADER = "date,type,category,amount,mode,note";
    private static final int MAX_ROWS = 5000;

    private final TransactionService transactionService;
    private final CategoryService categoryService;
    private final CategoryRepository categories;

    public CsvService(TransactionService transactionService, CategoryService categoryService,
                      CategoryRepository categories) {
        this.transactionService = transactionService;
        this.categoryService = categoryService;
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public String exportTransactions(Integer userId) {
        StringBuilder csv = new StringBuilder(HEADER).append('\n');
        for (TransactionResponse transaction : transactionService.list(userId)) {
            csv.append(csvValue(transaction.txnDate().toString())).append(',')
                    .append(csvValue(transaction.type().name())).append(',')
                    .append(csvValue(transaction.categoryName())).append(',')
                    .append(csvValue(transaction.amount().toPlainString())).append(',')
                    .append(csvValue(transaction.paymentMode())).append(',')
                    .append(csvValue(transaction.note())).append('\n');
        }
        return csv.toString();
    }

    @Transactional
    public CsvImportResponse importTransactions(Integer userId, MultipartFile file) {
        if (file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a CSV file to import.");
        }
        try {
            return importTransactions(userId, new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The CSV file could not be read.");
        }
    }

    @Transactional
    public CsvImportResponse importTransactions(Integer userId, String csvText) {
        if (csvText == null || csvText.trim().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The CSV file is empty.");
        }

        if (csvText.charAt(0) == '\uFEFF') {
            csvText = csvText.substring(1);                   // Excel's "UTF-8 with BOM"
        }
        List<String[]> rows = parseCsv(csvText);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The CSV file has no data.");
        }

        String[] header = rows.get(0);
        if (!HEADER.equals(normalizeHeader(header))) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "CSV header must be: " + HEADER);
        }
        if (rows.size() - 1 > MAX_ROWS) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Import at most " + MAX_ROWS + " rows at a time.");
        }

        // Every row is fully checked BEFORE it reaches the services. A service exception inside this one
        // database transaction would mark the whole import for rollback, so one bad row lost every row.
        Map<String, Integer> categoryIds = new HashMap<>();   // "Expense:food" -> id, one lookup per name

        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            String[] row = rows.get(i);
            if (row.length == 1 && row[0].trim().isEmpty()) {
                continue;
            }
            try {
                if (row.length != 6) {
                    throw new IllegalArgumentException("Expected 6 columns");
                }
                LocalDate date;
                try {
                    date = LocalDate.parse(row[0].trim());
                } catch (java.time.format.DateTimeParseException ex) {
                    throw new IllegalArgumentException("Date must use YYYY-MM-DD");
                }
                EntryType type;
                String typeText = row[1].trim();
                if ("income".equalsIgnoreCase(typeText)) {
                    type = EntryType.Income;
                } else if ("expense".equalsIgnoreCase(typeText)) {
                    type = EntryType.Expense;
                } else {
                    throw new IllegalArgumentException("Type must be Income or Expense");
                }
                String categoryName = row[2].trim();
                if (categoryName.isEmpty()) {
                    throw new IllegalArgumentException("Category is required");
                }
                if (categoryName.length() > 50) {
                    throw new IllegalArgumentException("Category must be 50 characters or fewer");
                }
                BigDecimal amount;
                try {
                    amount = new BigDecimal(row[3].trim().replace(",", ""));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Amount is not a number");
                }
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("Amount must be above zero");
                }
                if (amount.scale() > 2 || amount.precision() - amount.scale() > 8) {
                    throw new IllegalArgumentException("Amount must have up to 8 whole digits and 2 decimals");
                }
                String paymentMode = row[4].trim();
                if (paymentMode.isEmpty()) {
                    paymentMode = "Cash";
                }
                if (paymentMode.length() > 30) {
                    throw new IllegalArgumentException("Mode must be 30 characters or fewer");
                }
                String note = row[5].trim();
                if (note.length() > 255) {
                    throw new IllegalArgumentException("Note must be 255 characters or fewer");
                }

                String key = type.name() + ":" + categoryName.toLowerCase(Locale.ROOT);
                Integer categoryId = categoryIds.get(key);
                if (categoryId == null) {
                    categoryId = categories
                            .findByUser_UserIdAndTypeAndCategoryNameIgnoreCase(userId, type, categoryName)
                            .map(found -> found.getCategoryId())
                            .orElseGet(() -> categoryService.create(userId,
                                    new CategoryRequest(categoryName, type, null)).categoryId());
                    categoryIds.put(key, categoryId);
                }

                transactionService.create(userId, new TransactionRequest(
                        type, categoryId, amount.setScale(2), date, paymentMode, note));
                imported++;
            } catch (Exception ex) {
                skipped++;
                String message = ex instanceof ApiException api
                        ? api.getMessage()
                        : ex.getMessage();
                errors.add("Row " + (i + 1) + ": " + message);
            }
        }
        return new CsvImportResponse(imported, skipped, errors);
    }

    /** Header cells without an Excel BOM, spaces or capital letters, joined with commas. */
    static String normalizeHeader(String[] header) {
        String[] cells = new String[header.length];
        for (int i = 0; i < header.length; i++) {
            cells[i] = header[i].replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
        }
        return String.join(",", cells);
    }

    private static String csvValue(String value) {
        String safe = value == null ? "" : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    static List<String[]> parseCsv(String text) {
        List<String[]> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (ch == '"') {
                    quoted = false;
                } else {
                    field.append(ch);
                }
            } else if (ch == '"' && field.length() == 0) {
                quoted = true;
            } else if (ch == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                if (row.stream().anyMatch(value -> !value.isEmpty())) {
                    rows.add(row.toArray(String[]::new));
                }
                row = new ArrayList<>();
                field.setLength(0);
            } else {
                field.append(ch);
            }
        }
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row.toArray(String[]::new));
        }
        return rows;
    }
}

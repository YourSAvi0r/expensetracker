package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.CategoryResponse;
import com.expensetracker.dto.CsvImportResponse;
import com.expensetracker.dto.TransactionResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.enums.EntryType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.CategoryRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CsvServiceTest {

    @Mock
    private TransactionService transactions;
    @Mock
    private CategoryService categories;
    @Mock
    private CategoryRepository categoryRepository;

    private CsvService service;

    @BeforeEach
    void setUp() {
        service = new CsvService(transactions, categories, categoryRepository);
    }

    @Test
    void exportsFrontendCompatibleHeaderAndQuotedValues() {
        when(transactions.list(7)).thenReturn(List.of(new TransactionResponse(
                10L, EntryType.Expense, 12, "Food, Dining", "#AABBCC",
                new BigDecimal("250.50"), LocalDate.of(2026, 11, 28),
                "UPI", "Lunch \"special\"")));

        String csv = service.exportTransactions(7);

        assertTrue(csv.startsWith("date,type,category,amount,mode,note\n"));
        assertTrue(csv.contains("\"Food, Dining\""));
        assertTrue(csv.contains("\"Lunch \"\"special\"\"\""));
    }

    @Test
    void importsValidRowAndCreatesMissingCategory() {
        when(categoryRepository.findByUser_UserIdAndTypeAndCategoryNameIgnoreCase(
                7, EntryType.Expense, "Food")).thenReturn(Optional.empty());
        when(categories.create(org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(
                new CategoryResponse(12, "Food", EntryType.Expense, null, 0));
        when(transactions.create(org.mockito.ArgumentMatchers.eq(7),
                org.mockito.ArgumentMatchers.any())).thenReturn(
                new TransactionResponse(10L, EntryType.Expense, 12, "Food", null,
                        new BigDecimal("250.50"), LocalDate.of(2026, 11, 28),
                        "UPI", "Lunch"));

        CsvImportResponse response = service.importTransactions(7,
                "date,type,category,amount,mode,note\n"
                        + "2026-11-28,Expense,Food,250.50,UPI,Lunch\n");

        assertEquals(1, response.imported());
        assertEquals(0, response.skipped());
    }

    @Test
    void rejectsInvalidHeader() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.importTransactions(7, "date,type,amount\n2026-11-28,Expense,10\n"));

        assertEquals(400, error.getStatus().value());
    }

    @Test
    void parsesQuotedCommaAndEscapedQuote() {
        List<String[]> rows = CsvService.parseCsv(
                "date,type,category,amount,mode,note\n"
                        + "\"2026-11-28\",Expense,\"Food, Dining\",10,UPI,\"Lunch \"\"special\"\"\"\n");

        assertEquals("Food, Dining", rows.get(1)[2]);
        assertEquals("Lunch \"special\"", rows.get(1)[5]);
    }
}

package com.expensetracker.service;

import com.expensetracker.dto.DatabaseHealthResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Checks that the backend can reach MySQL and that the existing schema is present.
 * It ONLY runs SELECT statements, so it can never change or delete data.
 */
@Service
public class DatabaseHealthService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseHealthService.class);

    /** The 12 tables created by expense_tracker_schema.sql */
    private static final List<String> EXPECTED_TABLES = List.of(
            "users", "user_profiles", "user_sessions", "password_resets", "default_categories",
            "categories", "transactions", "budgets", "loans", "notes", "note_attachments", "activity_log");

    /** The 7 views created by expense_tracker_schema.sql */
    private static final List<String> EXPECTED_VIEWS = List.of(
            "v_transaction_history", "v_monthly_summary", "v_category_expense", "v_budget_vs_actual",
            "v_user_balance", "v_loan_summary", "v_loan_totals");

    private final JdbcTemplate jdbc;

    public DatabaseHealthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DatabaseHealthResponse check() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
            String version = jdbc.queryForObject("SELECT VERSION()", String.class);

            if (database == null) {
                return down("Connected to MySQL, but no database is selected. Check DB_NAME.");
            }

            Set<String> tables = lowerCaseNames("BASE TABLE");
            Set<String> views = lowerCaseNames("VIEW");

            List<String> missingTables = EXPECTED_TABLES.stream().filter(t -> !tables.contains(t)).toList();
            List<String> missingViews = EXPECTED_VIEWS.stream().filter(v -> !views.contains(v)).toList();

            boolean complete = missingTables.isEmpty() && missingViews.isEmpty();
            return new DatabaseHealthResponse(
                    complete ? "UP" : "SCHEMA_INCOMPLETE",
                    complete ? "Connected. All expected tables and views exist."
                             : "Connected, but some schema objects are missing. Import expense_tracker_schema.sql.",
                    database, version,
                    EXPECTED_TABLES.size(), EXPECTED_TABLES.size() - missingTables.size(), missingTables,
                    EXPECTED_VIEWS.size(), EXPECTED_VIEWS.size() - missingViews.size(), missingViews);
        } catch (RuntimeException ex) {
            // Full details go to the server log only. The API never leaks host names or user names.
            log.warn("Database health check failed: {}", ex.toString());
            return down("Cannot use the database. Check that MySQL is running and that DB_HOST, DB_PORT, "
                    + "DB_NAME, DB_USERNAME and DB_PASSWORD are correct. See the server log for details.");
        }
    }

    private Set<String> lowerCaseNames(String tableType) {
        List<String> names = jdbc.queryForList(
                "SELECT TABLE_NAME FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = '" + tableType + "'",
                String.class);
        Set<String> result = new HashSet<>();
        for (String name : names) {
            result.add(name.toLowerCase(Locale.ROOT));
        }
        return result;
    }

    private DatabaseHealthResponse down(String message) {
        return new DatabaseHealthResponse("DOWN", message, null, null,
                EXPECTED_TABLES.size(), 0, EXPECTED_TABLES,
                EXPECTED_VIEWS.size(), 0, EXPECTED_VIEWS);
    }
}

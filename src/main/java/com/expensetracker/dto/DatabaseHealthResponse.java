package com.expensetracker.dto;

import java.util.List;

/**
 * JSON returned by GET /api/health/db.
 * status is one of: UP, SCHEMA_INCOMPLETE, DOWN.
 */
public record DatabaseHealthResponse(
        String status,
        String message,
        String databaseName,
        String mysqlVersion,
        int tablesExpected,
        int tablesFound,
        List<String> missingTables,
        int viewsExpected,
        int viewsFound,
        List<String> missingViews) {
}

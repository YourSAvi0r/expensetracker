package com.expensetracker.dto;

import java.util.List;

/** JSON returned by GET /api/diagnostics/mappings. status is OK or PROBLEMS_FOUND. */
public record MappingCheckResponse(String status, int entitiesMapped, List<EntityCheckResult> entities) {
}

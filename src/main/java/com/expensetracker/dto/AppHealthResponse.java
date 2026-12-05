package com.expensetracker.dto;

import java.time.Instant;

/** JSON returned by GET /api/health. A "record" is a short way to write an immutable data class. */
public record AppHealthResponse(String status, String application, Instant serverTimeUtc) {
}

package com.expensetracker.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Every error of this API has this shape, so the frontend needs only one error handler.
 * fieldErrors holds one message per invalid field (empty when the error is not about a field).
 */
public record ApiError(Instant timestamp, int status, String error, String message,
                       Map<String, String> fieldErrors) {
}

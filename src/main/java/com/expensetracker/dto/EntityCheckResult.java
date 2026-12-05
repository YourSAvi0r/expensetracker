package com.expensetracker.dto;

/** Result for one entity: how many rows its table has and whether a real row could be loaded. */
public record EntityCheckResult(String entity, long rows, boolean sampleRowLoaded, String error) {
}

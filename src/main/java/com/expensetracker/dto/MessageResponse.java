package com.expensetracker.dto;

/** A plain {"message": "..."} reply, for example after logging out. */
public record MessageResponse(String message) {
}

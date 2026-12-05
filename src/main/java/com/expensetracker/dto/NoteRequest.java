package com.expensetracker.dto;

import jakarta.validation.constraints.Size;

public record NoteRequest(
        @Size(max = 100, message = "Title must be 100 characters or fewer.")
        String title,
        @Size(max = 65535, message = "Note body is too long.")
        String body) {
}

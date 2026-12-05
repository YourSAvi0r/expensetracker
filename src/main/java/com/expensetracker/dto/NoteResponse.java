package com.expensetracker.dto;

import java.time.LocalDateTime;
import java.util.List;

public record NoteResponse(
        Integer noteId,
        String title,
        String body,
        LocalDateTime updatedAt,
        List<NoteAttachmentResponse> attachments) {
}

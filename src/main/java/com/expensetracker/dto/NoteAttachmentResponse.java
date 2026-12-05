package com.expensetracker.dto;

import com.expensetracker.entity.enums.FileKind;

public record NoteAttachmentResponse(
        Integer attachmentId,
        String fileName,
        FileKind fileKind,
        String mimeType,
        Integer fileSize,
        Short sortOrder) {
}

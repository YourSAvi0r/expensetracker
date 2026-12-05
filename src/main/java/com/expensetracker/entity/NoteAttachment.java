package com.expensetracker.entity;

import com.expensetracker.entity.enums.FileKind;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Table note_attachments: image / PDF bytes. To LIST attachments later we will use queries that select
 * only the small columns (never fileData); fileData is read only when a file is opened or downloaded.
 */
@Entity
@Table(name = "note_attachments")
@Getter @Setter @NoArgsConstructor
public class NoteAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attachment_id")
    private Integer attachmentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "note_id", nullable = false, updatable = false)
    private Note note;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_kind", nullable = false, columnDefinition = "enum('image','pdf')")
    private FileKind fileKind;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "file_size", nullable = false)                // bytes, INT UNSIGNED, max 5 MB (CHECK)
    private Integer fileSize;

    @Column(name = "file_data", nullable = false, columnDefinition = "mediumblob")
    private byte[] fileData;

    @Column(name = "sort_order", nullable = false)               // SMALLINT UNSIGNED
    private Short sortOrder = 0;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;
}

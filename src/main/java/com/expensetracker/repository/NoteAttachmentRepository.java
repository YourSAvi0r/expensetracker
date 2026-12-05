package com.expensetracker.repository;

import com.expensetracker.entity.NoteAttachment;
import com.expensetracker.entity.enums.FileKind;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoteAttachmentRepository extends JpaRepository<NoteAttachment, Integer> {

    interface AttachmentMetadata {
        Integer getNoteId();
        Integer getAttachmentId();
        String getFileName();
        FileKind getFileKind();
        String getMimeType();
        Integer getFileSize();
        Short getSortOrder();
    }

    @Query("""
            select a.note.noteId as noteId,
                   a.attachmentId as attachmentId,
                   a.fileName as fileName,
                   a.fileKind as fileKind,
                   a.mimeType as mimeType,
                   a.fileSize as fileSize,
                   a.sortOrder as sortOrder
            from NoteAttachment a
            where a.note.noteId = :noteId
            order by a.sortOrder asc, a.attachmentId asc
            """)
    List<AttachmentMetadata> findMetadataByNoteId(@Param("noteId") Integer noteId);

    /** Attachment details (never the bytes) of many notes in ONE query, for the notes list. */
    @Query("""
            select a.note.noteId as noteId,
                   a.attachmentId as attachmentId,
                   a.fileName as fileName,
                   a.fileKind as fileKind,
                   a.mimeType as mimeType,
                   a.fileSize as fileSize,
                   a.sortOrder as sortOrder
            from NoteAttachment a
            where a.note.noteId in :noteIds
            order by a.note.noteId asc, a.sortOrder asc, a.attachmentId asc
            """)
    List<AttachmentMetadata> findMetadataByNoteIds(@Param("noteIds") Collection<Integer> noteIds);

    Optional<NoteAttachment> findByAttachmentIdAndNote_NoteIdAndNote_User_UserId(
            Integer attachmentId, Integer noteId, Integer userId);

    long countByNote_NoteId(Integer noteId);
}

package com.expensetracker.service;

import com.expensetracker.dto.NoteAttachmentResponse;
import com.expensetracker.dto.NoteRequest;
import com.expensetracker.dto.NoteResponse;
import com.expensetracker.entity.Note;
import com.expensetracker.entity.NoteAttachment;
import com.expensetracker.entity.User;
import com.expensetracker.entity.enums.FileKind;
import com.expensetracker.entity.enums.ActivityAction;
import com.expensetracker.entity.enums.ActivityEntityType;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.NoteAttachmentRepository;
import com.expensetracker.repository.NoteRepository;
import com.expensetracker.repository.UserRepository;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class NoteService {

    private static final long MAX_ATTACHMENT_SIZE = 5 * 1024 * 1024;

    private final NoteRepository notes;
    private final NoteAttachmentRepository attachments;
    private final UserRepository users;
    private final ActivityLogService activityLogs;

    public NoteService(NoteRepository notes, NoteAttachmentRepository attachments,
                       UserRepository users) {
        this(notes, attachments, users, null);
    }

    @Autowired
    public NoteService(NoteRepository notes, NoteAttachmentRepository attachments,
                       UserRepository users, ActivityLogService activityLogs) {
        this.notes = notes;
        this.attachments = attachments;
        this.users = users;
        this.activityLogs = activityLogs;
    }

    @Transactional(readOnly = true)
    public List<NoteResponse> list(Integer userId) {
        List<Note> found = notes.findAllByUser_UserIdOrderByUpdatedAtDescNoteIdDesc(userId);
        if (found.isEmpty()) {
            return List.of();
        }
        // One query for the attachments of ALL notes (was one query per note).
        Map<Integer, List<NoteAttachmentResponse>> filesByNote = attachments
                .findMetadataByNoteIds(found.stream().map(Note::getNoteId).toList()).stream()
                .collect(Collectors.groupingBy(NoteAttachmentRepository.AttachmentMetadata::getNoteId,
                        Collectors.mapping(NoteService::toAttachmentResponse, Collectors.toList())));
        return found.stream()
                .map(note -> new NoteResponse(note.getNoteId(), note.getTitle(), note.getBody(),
                        note.getUpdatedAt(), filesByNote.getOrDefault(note.getNoteId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public NoteResponse get(Integer userId, Integer noteId) {
        return toResponse(findOwnedNote(userId, noteId));
    }

    @Transactional
    public NoteResponse create(Integer userId, NoteRequest request) {
        String title = request.title() == null ? "" : request.title().trim();
        String body = request.body() == null ? "" : request.body().trim();
        if (title.isEmpty() && body.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Enter a title or note body.",
                    Map.of("body", "Write a title or note body."));
        }

        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));
        Note note = new Note();
        note.setUser(user);
        note.setTitle(title);
        note.setBody(body.isEmpty() ? null : body);
        Note saved = notes.saveAndFlush(note);
        recordActivity(userId, ActivityAction.added,
                "Added note " + (saved.getTitle().isEmpty() ? "untitled" : saved.getTitle()));
        return toResponse(saved);
    }

    @Transactional
    public NoteResponse update(Integer userId, Integer noteId, NoteRequest request) {
        Note note = findOwnedNote(userId, noteId);
        String title = request.title() == null ? "" : request.title().trim();
        String body = request.body() == null ? "" : request.body().trim();
        if (title.isEmpty() && body.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Enter a title or note body.",
                    Map.of("body", "Write a title or note body."));
        }
        note.setTitle(title);
        note.setBody(body.isEmpty() ? null : body);
        Note saved = notes.saveAndFlush(note);
        recordActivity(userId, ActivityAction.updated,
                "Updated note " + (saved.getTitle().isEmpty() ? "untitled" : saved.getTitle()));
        return toResponse(saved);
    }

    @Transactional
    public void delete(Integer userId, Integer noteId) {
        Note note = findOwnedNote(userId, noteId);
        notes.delete(note);
        recordActivity(userId, ActivityAction.deleted,
                "Deleted note " + (note.getTitle().isEmpty() ? "untitled" : note.getTitle()));
    }

    @Transactional
    public NoteAttachmentResponse upload(Integer userId, Integer noteId, MultipartFile file) {
        Note note = findOwnedNote(userId, noteId);
        validateAttachment(file);
        String mime = file.getContentType();
        FileKind kind = mime != null && mime.startsWith("image/") ? FileKind.image : FileKind.pdf;

        NoteAttachment attachment = new NoteAttachment();
        attachment.setNote(note);
        attachment.setFileName(cleanFileName(file.getOriginalFilename()));
        attachment.setFileKind(kind);
        attachment.setMimeType(mime);
        attachment.setFileSize((int) file.getSize());
        attachment.setSortOrder((short) attachments.countByNote_NoteId(noteId));
        try {
            attachment.setFileData(file.getBytes());
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The attachment could not be read.");
        }

        NoteAttachment saved = attachments.saveAndFlush(attachment);
        recordActivity(userId, ActivityAction.updated,
                "Added attachment " + saved.getFileName());
        return new NoteAttachmentResponse(saved.getAttachmentId(), saved.getFileName(),
                saved.getFileKind(), saved.getMimeType(), saved.getFileSize(), saved.getSortOrder());
    }

    @Transactional(readOnly = true)
    public NoteAttachment download(Integer userId, Integer noteId, Integer attachmentId) {
        return attachments.findByAttachmentIdAndNote_NoteIdAndNote_User_UserId(
                        attachmentId, noteId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Attachment not found."));
    }

    @Transactional
    public void deleteAttachment(Integer userId, Integer noteId, Integer attachmentId) {
        NoteAttachment attachment = attachments.findByAttachmentIdAndNote_NoteIdAndNote_User_UserId(
                        attachmentId, noteId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Attachment not found."));
        attachments.delete(attachment);
        recordActivity(userId, ActivityAction.deleted,
                "Deleted attachment " + attachment.getFileName());
    }

    /** Keeps only the last path part, removes control characters and fits the 255-character column. */
    static String cleanFileName(String original) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
                .replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (name.isEmpty()) {
            name = "attachment";
        }
        return name.length() <= 255 ? name : name.substring(name.length() - 255);
    }

    private Note findOwnedNote(Integer userId, Integer noteId) {
        return notes.findByNoteIdAndUser_UserId(noteId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Note not found."));
    }

    private void validateAttachment(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a file to attach.");
        }
        if (file.getSize() > MAX_ATTACHMENT_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Attachment must be 5 MB or smaller.");
        }
        String mime = file.getContentType();
        if (mime == null
                || (!mime.startsWith("image/")
                && !"application/pdf".equalsIgnoreCase(mime))) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Only image or PDF attachments are allowed.");
        }
        if (mime.toLowerCase(java.util.Locale.ROOT).contains("svg")) {
            // SVG files can carry scripts that would run when the attachment is opened.
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "SVG images cannot be attached. Use JPEG, PNG, WebP or PDF.");
        }
    }

    private NoteResponse toResponse(Note note) {
        List<NoteAttachmentResponse> files = attachments.findMetadataByNoteId(note.getNoteId()).stream()
                .map(NoteService::toAttachmentResponse)
                .toList();
        return new NoteResponse(note.getNoteId(), note.getTitle(), note.getBody(),
                note.getUpdatedAt(), files);
    }

    private static NoteAttachmentResponse toAttachmentResponse(NoteAttachmentRepository.AttachmentMetadata m) {
        return new NoteAttachmentResponse(m.getAttachmentId(), m.getFileName(), m.getFileKind(),
                m.getMimeType(), m.getFileSize(), m.getSortOrder());
    }

    private void recordActivity(Integer userId, ActivityAction action, String description) {
        if (activityLogs != null) {
            activityLogs.record(userId, action, ActivityEntityType.note, description);
        }
    }
}

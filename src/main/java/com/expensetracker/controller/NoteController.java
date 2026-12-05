package com.expensetracker.controller;

import com.expensetracker.dto.NoteRequest;
import com.expensetracker.dto.NoteResponse;
import com.expensetracker.dto.NoteAttachmentResponse;
import com.expensetracker.entity.NoteAttachment;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.NoteService;
import jakarta.validation.Valid;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/notes")
public class NoteController {

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    @GetMapping
    public List<NoteResponse> list(@AuthenticationPrincipal AuthenticatedUser me) {
        return noteService.list(me.userId());
    }

    @GetMapping("/{noteId}")
    public NoteResponse get(@AuthenticationPrincipal AuthenticatedUser me,
                            @PathVariable Integer noteId) {
        return noteService.get(me.userId(), noteId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NoteResponse create(@AuthenticationPrincipal AuthenticatedUser me,
                               @Valid @RequestBody NoteRequest request) {
        return noteService.create(me.userId(), request);
    }

    @PutMapping("/{noteId}")
    public NoteResponse update(@AuthenticationPrincipal AuthenticatedUser me,
                               @PathVariable Integer noteId,
                               @Valid @RequestBody NoteRequest request) {
        return noteService.update(me.userId(), noteId, request);
    }

    @DeleteMapping("/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser me,
                       @PathVariable Integer noteId) {
        noteService.delete(me.userId(), noteId);
    }

    @PostMapping(value = "/{noteId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<NoteAttachmentResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser me,
            @PathVariable Integer noteId,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(noteService.upload(me.userId(), noteId, file));
    }

    /**
     * The file itself. ?inline=true lets the browser show it (PDF viewer, image); otherwise it downloads.
     * Attachments never change after upload, so the browser may keep a private copy for a day.
     */
    @GetMapping("/{noteId}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal AuthenticatedUser me,
                                           @PathVariable Integer noteId,
                                           @PathVariable Integer attachmentId,
                                           @RequestParam(name = "inline", defaultValue = "false") boolean inline) {
        NoteAttachment attachment = noteService.download(me.userId(), noteId, attachmentId);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(attachment.getFileName(), StandardCharsets.UTF_8)
                .build();
        MediaType type;
        try {
            type = MediaType.parseMediaType(attachment.getMimeType());
        } catch (RuntimeException ex) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=86400")
                .contentType(type)
                .body(attachment.getFileData());
    }

    @DeleteMapping("/{noteId}/attachments/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAttachment(@AuthenticationPrincipal AuthenticatedUser me,
                                 @PathVariable Integer noteId,
                                 @PathVariable Integer attachmentId) {
        noteService.deleteAttachment(me.userId(), noteId, attachmentId);
    }
}

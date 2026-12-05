package com.expensetracker.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.expensetracker.dto.NoteRequest;
import com.expensetracker.dto.NoteResponse;
import com.expensetracker.entity.Note;
import com.expensetracker.entity.NoteAttachment;
import com.expensetracker.entity.User;
import com.expensetracker.exception.ApiException;
import com.expensetracker.repository.NoteAttachmentRepository;
import com.expensetracker.repository.NoteRepository;
import com.expensetracker.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class NoteServiceTest {

    @Mock
    private NoteRepository notes;
    @Mock
    private NoteAttachmentRepository attachments;
    @Mock
    private UserRepository users;

    private NoteService service;

    @BeforeEach
    void setUp() {
        service = new NoteService(notes, attachments, users);
    }

    @Test
    void createsTrimmedNoteForAuthenticatedUser() {
        User user = new User();
        user.setUserId(7);
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(notes.saveAndFlush(any(Note.class))).thenAnswer(invocation -> {
            Note note = invocation.getArgument(0);
            note.setNoteId(40);
            return note;
        });
        when(attachments.findMetadataByNoteId(40)).thenReturn(List.of());

        NoteResponse response = service.create(7, new NoteRequest("  Reminder  ", "  Pay bill  "));

        assertEquals("Reminder", response.title());
        assertEquals("Pay bill", response.body());
        assertEquals(40, response.noteId());
    }

    @Test
    void rejectsEmptyNote() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.create(7, new NoteRequest("  ", "  ")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(notes, never()).saveAndFlush(any(Note.class));
    }

    @Test
    void rejectsUnsupportedAttachmentType() {
        Note note = ownedNote();
        when(notes.findByNoteIdAndUser_UserId(40, 7)).thenReturn(Optional.of(note));
        MockMultipartFile file = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", new byte[]{1, 2, 3});

        ApiException error = assertThrows(ApiException.class,
                () -> service.upload(7, 40, file));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(attachments, never()).saveAndFlush(any(NoteAttachment.class));
    }

    @Test
    void rejectsOversizedAttachment() {
        Note note = ownedNote();
        when(notes.findByNoteIdAndUser_UserId(40, 7)).thenReturn(Optional.of(note));
        MockMultipartFile file = new MockMultipartFile(
                "file", "large.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1]);

        ApiException error = assertThrows(ApiException.class,
                () -> service.upload(7, 40, file));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(attachments, never()).saveAndFlush(any(NoteAttachment.class));
    }

    @Test
    void downloadsOnlyOwnedAttachment() {
        NoteAttachment attachment = new NoteAttachment();
        attachment.setAttachmentId(55);
        attachment.setFileName("photo.jpg");
        attachment.setMimeType("image/jpeg");
        attachment.setFileData(new byte[]{9, 8, 7});
        when(attachments.findByAttachmentIdAndNote_NoteIdAndNote_User_UserId(55, 40, 7))
                .thenReturn(Optional.of(attachment));

        NoteAttachment found = service.download(7, 40, 55);

        assertEquals("photo.jpg", found.getFileName());
        assertArrayEquals(new byte[]{9, 8, 7}, found.getFileData());
    }

    private Note ownedNote() {
        Note note = new Note();
        note.setNoteId(40);
        note.setTitle("Reminder");
        note.setBody("Pay bill");
        return note;
    }
}

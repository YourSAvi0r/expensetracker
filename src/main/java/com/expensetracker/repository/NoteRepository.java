package com.expensetracker.repository;

import com.expensetracker.entity.Note;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoteRepository extends JpaRepository<Note, Integer> {

    Optional<Note> findByNoteIdAndUser_UserId(Integer noteId, Integer userId);

    List<Note> findAllByUser_UserIdOrderByUpdatedAtDescNoteIdDesc(Integer userId);
}

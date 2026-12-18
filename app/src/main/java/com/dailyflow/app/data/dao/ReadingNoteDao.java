package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.ReadingNoteEntity;

import java.util.List;

@Dao
public interface ReadingNoteDao {

    @Query("SELECT * FROM reading_notes ORDER BY createdAt DESC, id DESC")
    LiveData<List<ReadingNoteEntity>> observeAll();

    @Query("SELECT * FROM reading_notes WHERE bookId = :bookId "
            + "ORDER BY CASE WHEN pageNumber = 0 THEN 1 ELSE 0 END, pageNumber ASC, "
            + "createdAt DESC")
    LiveData<List<ReadingNoteEntity>> observeForBook(long bookId);

    @Query("SELECT * FROM reading_notes ORDER BY createdAt DESC, id DESC")
    List<ReadingNoteEntity> getAllSync();

    @Query("SELECT * FROM reading_notes WHERE id = :id LIMIT 1")
    ReadingNoteEntity getByIdSync(long id);

    @Insert
    long insert(ReadingNoteEntity note);

    @Update
    void update(ReadingNoteEntity note);

    @Delete
    void delete(ReadingNoteEntity note);

    @Query("DELETE FROM reading_notes WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM reading_notes")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM reading_notes")
    int countSync();
}

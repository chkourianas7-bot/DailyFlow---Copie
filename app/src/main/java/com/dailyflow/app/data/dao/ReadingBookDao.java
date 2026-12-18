package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.ReadingBookEntity;

import java.util.List;

@Dao
public interface ReadingBookDao {

    /** Currently reading first, then planned, paused and completed. */
    @Query("SELECT * FROM reading_books ORDER BY "
            + "CASE status WHEN 'READING' THEN 0 WHEN 'PLANNED' THEN 1 "
            + "WHEN 'PAUSED' THEN 2 ELSE 3 END, updatedAt DESC")
    LiveData<List<ReadingBookEntity>> observeAll();

    @Query("SELECT * FROM reading_books ORDER BY "
            + "CASE status WHEN 'READING' THEN 0 WHEN 'PLANNED' THEN 1 "
            + "WHEN 'PAUSED' THEN 2 ELSE 3 END, updatedAt DESC")
    List<ReadingBookEntity> getAllSync();

    @Query("SELECT * FROM reading_books WHERE id = :id LIMIT 1")
    ReadingBookEntity getByIdSync(long id);

    @Query("SELECT * FROM reading_books WHERE id = :id LIMIT 1")
    LiveData<ReadingBookEntity> observeById(long id);

    @Insert
    long insert(ReadingBookEntity book);

    @Update
    void update(ReadingBookEntity book);

    @Delete
    void delete(ReadingBookEntity book);

    @Query("DELETE FROM reading_books WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM reading_books")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM reading_books")
    int countSync();
}

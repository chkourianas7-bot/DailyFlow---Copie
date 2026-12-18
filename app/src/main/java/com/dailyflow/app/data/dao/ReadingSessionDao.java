package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.ReadingSessionEntity;

import java.util.List;

@Dao
public interface ReadingSessionDao {

    @Query("SELECT * FROM reading_sessions ORDER BY date DESC, id DESC")
    LiveData<List<ReadingSessionEntity>> observeAll();

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId "
            + "ORDER BY date DESC, id DESC")
    LiveData<List<ReadingSessionEntity>> observeForBook(long bookId);

    @Query("SELECT * FROM reading_sessions ORDER BY date DESC, id DESC")
    List<ReadingSessionEntity> getAllSync();

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId "
            + "ORDER BY date DESC, id DESC")
    List<ReadingSessionEntity> getForBookSync(long bookId);

    @Query("SELECT * FROM reading_sessions WHERE id = :id LIMIT 1")
    ReadingSessionEntity getByIdSync(long id);

    @Query("SELECT * FROM reading_sessions WHERE date BETWEEN :startDate AND :endDate "
            + "ORDER BY date ASC, id ASC")
    List<ReadingSessionEntity> getBetweenSync(String startDate, String endDate);

    @Query("SELECT MAX(endPage) FROM reading_sessions WHERE bookId = :bookId")
    Integer maxEndPageSync(long bookId);

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId AND id != :excludeId "
            + "AND startPage <= :endPage AND endPage >= :startPage LIMIT 1")
    ReadingSessionEntity findOverlapSync(long bookId, int startPage, int endPage,
                                         long excludeId);

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId AND date = :date "
            + "AND startPage = :startPage AND endPage = :endPage AND id != :excludeId LIMIT 1")
    ReadingSessionEntity findDuplicateSync(long bookId, String date, int startPage,
                                           int endPage, long excludeId);

    @Insert
    long insert(ReadingSessionEntity session);

    @Update
    void update(ReadingSessionEntity session);

    @Delete
    void delete(ReadingSessionEntity session);

    @Query("DELETE FROM reading_sessions WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM reading_sessions")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM reading_sessions")
    int countSync();
}

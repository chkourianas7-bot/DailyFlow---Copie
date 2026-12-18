package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.dailyflow.app.data.entity.DailyNoteEntity;

import java.util.List;

@Dao
public interface DailyNoteDao {

    @Query("SELECT * FROM daily_notes WHERE date = :date LIMIT 1")
    LiveData<DailyNoteEntity> observeByDate(String date);

    @Query("SELECT * FROM daily_notes ORDER BY date ASC")
    List<DailyNoteEntity> getAllSync();

    @Query("SELECT * FROM daily_notes WHERE date = :date LIMIT 1")
    DailyNoteEntity getByDateSync(String date);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(DailyNoteEntity note);

    @Query("DELETE FROM daily_notes WHERE date = :date")
    void deleteByDate(String date);

    @Query("DELETE FROM daily_notes")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM daily_notes")
    int countSync();
}

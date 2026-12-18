package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.dailyflow.app.data.entity.ReadingGoalEntity;

import java.util.List;

@Dao
public interface ReadingGoalDao {

    @Query("SELECT * FROM reading_goals ORDER BY period ASC")
    LiveData<List<ReadingGoalEntity>> observeAll();

    @Query("SELECT * FROM reading_goals ORDER BY period ASC")
    List<ReadingGoalEntity> getAllSync();

    @Query("SELECT * FROM reading_goals WHERE period = :period LIMIT 1")
    ReadingGoalEntity getByPeriodSync(String period);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(ReadingGoalEntity goal);

    @Query("DELETE FROM reading_goals WHERE period = :period")
    void deleteByPeriod(String period);

    @Query("DELETE FROM reading_goals")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM reading_goals")
    int countSync();
}

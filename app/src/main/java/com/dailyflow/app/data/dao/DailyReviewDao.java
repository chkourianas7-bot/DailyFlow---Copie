package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.dailyflow.app.data.entity.DailyReviewEntity;

import java.util.List;

@Dao
public interface DailyReviewDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(DailyReviewEntity review);

    @Query("SELECT * FROM daily_reviews WHERE date = :date LIMIT 1")
    DailyReviewEntity getByDateSync(String date);

    @Query("SELECT * FROM daily_reviews ORDER BY date DESC")
    LiveData<List<DailyReviewEntity>> observeAll();

    @Query("SELECT * FROM daily_reviews ORDER BY date DESC")
    List<DailyReviewEntity> getAllSync();

    @Query("DELETE FROM daily_reviews")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM daily_reviews")
    int countSync();
}

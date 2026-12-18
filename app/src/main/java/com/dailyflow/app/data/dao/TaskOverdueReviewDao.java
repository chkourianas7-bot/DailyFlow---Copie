package com.dailyflow.app.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;

import java.util.List;

@Dao
public interface TaskOverdueReviewDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(TaskOverdueReviewEntity review);

    @Query("SELECT * FROM task_overdue_reviews WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate LIMIT 1")
    TaskOverdueReviewEntity getForOccurrenceSync(long taskId, String occurrenceDate);

    @Query("SELECT EXISTS(SELECT 1 FROM task_overdue_reviews WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate)")
    boolean existsForOccurrence(long taskId, String occurrenceDate);

    @Query("SELECT * FROM task_overdue_reviews ORDER BY decidedAt DESC")
    List<TaskOverdueReviewEntity> getAllSync();

    @Query("DELETE FROM task_overdue_reviews")
    void deleteAll();
}

package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.dailyflow.app.data.entity.TaskCompletionEntity;

import java.util.List;

@Dao
public interface TaskCompletionDao {

    @Query("SELECT * FROM task_completions ORDER BY date DESC")
    LiveData<List<TaskCompletionEntity>> observeAll();

    @Query("SELECT * FROM task_completions ORDER BY date DESC")
    List<TaskCompletionEntity> getAllSync();

    @Query("SELECT * FROM task_completions WHERE taskId = :taskId AND date = :date LIMIT 1")
    TaskCompletionEntity getForDateSync(long taskId, String date);

    @Query("SELECT * FROM task_completions WHERE date = :date")
    List<TaskCompletionEntity> getForDateListSync(String date);

    @Query("SELECT * FROM task_completions WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    List<TaskCompletionEntity> getBetweenSync(String startDate, String endDate);

    @Query("SELECT * FROM task_completions WHERE taskId = :taskId ORDER BY date DESC LIMIT 1")
    TaskCompletionEntity getLatestForTaskSync(long taskId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(TaskCompletionEntity completion);

    @Query("DELETE FROM task_completions WHERE taskId = :taskId AND date = :date")
    void deleteForDate(long taskId, String date);

    @Query("DELETE FROM task_completions WHERE taskId = :taskId")
    void deleteForTask(long taskId);

    @Query("DELETE FROM task_completions")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM task_completions")
    int countSync();
}

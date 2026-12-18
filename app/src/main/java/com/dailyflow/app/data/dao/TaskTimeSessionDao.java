package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

import java.util.List;

@Dao
public interface TaskTimeSessionDao {

    @Insert
    long insert(TaskTimeSessionEntity session);

    @Update
    void update(TaskTimeSessionEntity session);

    @Query("SELECT * FROM task_time_sessions WHERE activeSlot = 1 LIMIT 1")
    TaskTimeSessionEntity getActiveSync();

    @Query("SELECT * FROM task_time_sessions WHERE activeSlot = 1 LIMIT 1")
    LiveData<TaskTimeSessionEntity> observeActive();

    @Query("SELECT * FROM task_time_sessions WHERE state = 'RUNNING'")
    List<TaskTimeSessionEntity> getRunningSync();

    @Query("SELECT * FROM task_time_sessions WHERE id = :id LIMIT 1")
    TaskTimeSessionEntity getByIdSync(long id);

    @Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate AND activeSlot = 1 LIMIT 1")
    TaskTimeSessionEntity getActiveForTaskSync(long taskId, String occurrenceDate);

    @Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate ORDER BY startedAtEpochMillis ASC")
    List<TaskTimeSessionEntity> getForOccurrenceSync(long taskId, String occurrenceDate);

    @Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
            + "ORDER BY startedAtEpochMillis DESC")
    List<TaskTimeSessionEntity> getForTaskSync(long taskId);

    @Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
            + "ORDER BY startedAtEpochMillis DESC")
    LiveData<List<TaskTimeSessionEntity>> observeForTask(long taskId);

    @Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate ORDER BY startedAtEpochMillis ASC")
    LiveData<List<TaskTimeSessionEntity>> observeForOccurrence(long taskId,
                                                               String occurrenceDate);

    @Query("UPDATE task_time_sessions SET state = :state, activeSlot = NULL, "
            + "endedAtEpochMillis = :endedAt, durationSeconds = :durationSeconds "
            + "WHERE id = :id AND endedAtEpochMillis = 0")
    int close(long id, String state, long endedAt, long durationSeconds);

    @Query("UPDATE task_time_sessions SET state = 'INTERRUPTED', activeSlot = NULL "
            + "WHERE id = :id AND state = 'RUNNING'")
    int markInterrupted(long id);

    @Query("DELETE FROM task_time_sessions")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM task_time_sessions")
    int countSync();
}

package com.dailyflow.app.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.TaskReminderEntity;

import java.util.List;

@Dao
public interface TaskReminderDao {

    @Insert
    long insert(TaskReminderEntity reminder);

    @Update
    void update(TaskReminderEntity reminder);

    @Query("SELECT * FROM task_reminders WHERE status = 'SCHEDULED' "
            + "ORDER BY triggerAtEpochMillis ASC")
    List<TaskReminderEntity> getPendingSync();

    @Query("SELECT * FROM task_reminders WHERE taskId = :taskId "
            + "ORDER BY triggerAtEpochMillis DESC")
    List<TaskReminderEntity> getForTaskSync(long taskId);

    @Query("SELECT COUNT(*) FROM task_reminders WHERE taskId = :taskId "
            + "AND status = 'SCHEDULED'")
    int countScheduledForTask(long taskId);

    @Query("UPDATE task_reminders SET status = :status, updatedAt = :updatedAt "
            + "WHERE id = :id")
    int updateStatus(long id, String status, String updatedAt);

    @Query("UPDATE task_reminders SET status = 'CANCELLED', updatedAt = :updatedAt "
            + "WHERE taskId = :taskId AND status = 'SCHEDULED'")
    int cancelScheduledForTask(long taskId, String updatedAt);

    @Query("DELETE FROM task_reminders")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM task_reminders")
    int countSync();
}

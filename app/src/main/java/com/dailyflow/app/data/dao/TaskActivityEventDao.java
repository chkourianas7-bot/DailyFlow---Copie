package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.dailyflow.app.data.entity.TaskActivityEventEntity;

import java.util.List;

@Dao
public interface TaskActivityEventDao {

    @Insert
    long insert(TaskActivityEventEntity event);

    @Query("SELECT * FROM task_activity_events WHERE taskId = :taskId "
            + "ORDER BY createdAt DESC, id DESC")
    List<TaskActivityEventEntity> getForTaskSync(long taskId);

    @Query("SELECT * FROM task_activity_events WHERE taskId = :taskId "
            + "ORDER BY createdAt DESC, id DESC")
    LiveData<List<TaskActivityEventEntity>> observeForTask(long taskId);

    @Query("SELECT * FROM task_activity_events WHERE taskId = :taskId "
            + "AND occurrenceDate = :occurrenceDate ORDER BY createdAt ASC, id ASC")
    List<TaskActivityEventEntity> getForOccurrenceSync(long taskId, String occurrenceDate);

    @Query("SELECT COUNT(*) FROM task_activity_events WHERE taskId = :taskId")
    int countForTask(long taskId);

    @Query("DELETE FROM task_activity_events")
    void deleteAll();
}

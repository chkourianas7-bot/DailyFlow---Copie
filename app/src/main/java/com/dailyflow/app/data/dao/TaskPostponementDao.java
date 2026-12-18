package com.dailyflow.app.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.dailyflow.app.data.entity.TaskPostponementEntity;

import java.util.List;

@Dao
public interface TaskPostponementDao {

    @Insert
    long insert(TaskPostponementEntity postponement);

    @Query("SELECT * FROM task_postponements WHERE taskId = :taskId "
            + "ORDER BY createdAt DESC, id DESC")
    List<TaskPostponementEntity> getForTaskSync(long taskId);

    @Query("SELECT COUNT(*) FROM task_postponements WHERE taskId = :taskId")
    int countForTask(long taskId);

    @Query("DELETE FROM task_postponements")
    void deleteAll();
}

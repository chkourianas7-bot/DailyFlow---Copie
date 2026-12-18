package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.SubtaskEntity;

import java.util.List;

@Dao
public interface SubtaskDao {

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    LiveData<List<SubtaskEntity>> observeForTask(long taskId);

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    List<SubtaskEntity> getForTaskSync(long taskId);

    @Query("SELECT * FROM subtasks ORDER BY taskId ASC, sortOrder ASC, id ASC")
    LiveData<List<SubtaskEntity>> observeAll();

    @Query("SELECT * FROM subtasks ORDER BY taskId ASC, sortOrder ASC, id ASC")
    List<SubtaskEntity> getAllSync();

    @Query("SELECT COUNT(*) FROM subtasks WHERE taskId = :taskId")
    int countForTaskSync(long taskId);

    @Query("SELECT COUNT(*) FROM subtasks WHERE taskId = :taskId AND isDone = 1")
    int countDoneForTaskSync(long taskId);

    @Insert
    long insert(SubtaskEntity subtask);

    @Update
    void update(SubtaskEntity subtask);

    @Query("UPDATE subtasks SET isDone = :done WHERE id = :id")
    void setDone(long id, boolean done);

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    void deleteForTask(long taskId);

    @Query("DELETE FROM subtasks")
    void deleteAll();
}

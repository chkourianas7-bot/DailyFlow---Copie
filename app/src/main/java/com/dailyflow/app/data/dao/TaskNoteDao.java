package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.TaskNoteEntity;

import java.util.List;

@Dao
public interface TaskNoteDao {

    @Insert
    long insert(TaskNoteEntity note);

    @Update
    void update(TaskNoteEntity note);

    @Query("SELECT * FROM task_notes WHERE taskId = :taskId "
            + "ORDER BY createdAt DESC, id DESC")
    List<TaskNoteEntity> getForTaskSync(long taskId);

    @Query("SELECT * FROM task_notes WHERE taskId = :taskId "
            + "ORDER BY createdAt DESC, id DESC")
    LiveData<List<TaskNoteEntity>> observeForTask(long taskId);

    @Query("DELETE FROM task_notes")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM task_notes")
    int countSync();
}

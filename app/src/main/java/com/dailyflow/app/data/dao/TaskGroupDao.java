package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.TaskGroupEntity;

import java.util.List;

/** Data access for {@link TaskGroupEntity}. Routing relationships live on tasks.group_id. */
@Dao
public interface TaskGroupDao {

    @Query("SELECT * FROM task_groups ORDER BY position ASC, createdAt ASC")
    LiveData<List<TaskGroupEntity>> observeAll();

    @Query("SELECT * FROM task_groups ORDER BY position ASC, createdAt ASC")
    List<TaskGroupEntity> getAllSync();

    @Query("SELECT * FROM task_groups WHERE id = :id LIMIT 1")
    TaskGroupEntity getByIdSync(long id);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    long insert(TaskGroupEntity group);

    @Update
    void update(TaskGroupEntity group);

    @Delete
    void delete(TaskGroupEntity group);

    @Query("DELETE FROM task_groups")
    void deleteAll();

    @Query("UPDATE task_groups SET position = :position WHERE id = :id")
    void setPosition(long id, int position);

    /** Number of routed tasks currently assigned to the group. */
    @Query("SELECT COUNT(*) FROM tasks WHERE group_id = :groupId")
    int countTasksInGroup(long groupId);
}

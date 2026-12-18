package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.TaskEntity;

import java.util.List;

@Dao
public interface TaskDao {

    @Query("SELECT * FROM tasks WHERE isArchived = 0 ORDER BY createdAt DESC")
    LiveData<List<TaskEntity>> observeActive();

    @Query("SELECT * FROM tasks WHERE isArchived = 0 ORDER BY createdAt DESC")
    List<TaskEntity> getActiveSync();

    @Query("SELECT * FROM tasks ORDER BY createdAt DESC")
    List<TaskEntity> getAllSync();

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    TaskEntity getByIdSync(long id);

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    LiveData<TaskEntity> observeById(long id);

    @Query("SELECT * FROM tasks WHERE readingBookId = :bookId AND isArchived = 0")
    List<TaskEntity> getByReadingBookSync(long bookId);

    @Insert
    long insert(TaskEntity task);

    @Update
    void update(TaskEntity task);

    @Delete
    void delete(TaskEntity task);

    @Query("DELETE FROM tasks WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM tasks WHERE categoryId = :categoryId")
    void deleteByCategory(long categoryId);

    @Query("UPDATE tasks SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    void reassignCategory(long fromCategoryId, long toCategoryId);

    @Query("UPDATE tasks SET isFavorite = :favorite WHERE id = :id")
    void setFavorite(long id, boolean favorite);

    @Query("UPDATE tasks SET isArchived = :archived WHERE id = :id")
    void setArchived(long id, boolean archived);

    @Query("UPDATE tasks SET status = :status WHERE id = :id")
    void updateStatus(long id, String status);

    @Query("DELETE FROM tasks")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM tasks WHERE categoryId = :categoryId AND isArchived = 0")
    int countByCategorySync(long categoryId);

    @Query("SELECT COUNT(*) FROM tasks WHERE isArchived = 0")
    int countActiveSync();

    @Query("SELECT COUNT(*) FROM tasks")
    int countAllSync();
}

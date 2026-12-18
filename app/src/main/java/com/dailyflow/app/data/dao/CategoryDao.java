package com.dailyflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.model.CategoryWithCount;

import java.util.List;

@Dao
public interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY id ASC")
    LiveData<List<CategoryEntity>> observeAll();

    @Query("SELECT * FROM categories ORDER BY id ASC")
    List<CategoryEntity> getAllSync();

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    CategoryEntity getByIdSync(long id);

    @Query("SELECT c.*, " +
            "(SELECT COUNT(*) FROM tasks t WHERE t.categoryId = c.id AND t.isArchived = 0) AS taskCount " +
            "FROM categories c ORDER BY c.id ASC")
    LiveData<List<CategoryWithCount>> observeWithCounts();

    @Query("SELECT c.*, " +
            "(SELECT COUNT(*) FROM tasks t WHERE t.categoryId = c.id AND t.isArchived = 0) AS taskCount " +
            "FROM categories c ORDER BY c.id ASC")
    List<CategoryWithCount> getWithCountsSync();

    @Insert
    long insert(CategoryEntity category);

    @Update
    void update(CategoryEntity category);

    @Delete
    void delete(CategoryEntity category);

    @Query("DELETE FROM categories")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM categories")
    int countSync();
}

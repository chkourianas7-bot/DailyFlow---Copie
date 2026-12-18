package com.dailyflow.app.data.model;

import androidx.room.Embedded;

import com.dailyflow.app.data.entity.CategoryEntity;

/**
 * Category row with the number of active tasks, used by category management.
 */
public class CategoryWithCount {

    @Embedded
    public CategoryEntity category;

    public int taskCount;
}

package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.CategoryEntity;

import java.util.List;

public class TaskGroup {

    public final CategoryEntity category;
    public final List<TaskWithCategory> tasks;

    public TaskGroup(CategoryEntity category, List<TaskWithCategory> tasks) {
        this.category = category;
        this.tasks = tasks;
    }
}

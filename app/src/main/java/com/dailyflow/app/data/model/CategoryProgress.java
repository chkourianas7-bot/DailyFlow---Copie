package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.CategoryEntity;

public class CategoryProgress {

    public final CategoryEntity category;
    public final int activeTasks;
    public final int scheduledToday;
    public final int done;
    public final int percent;

    public CategoryProgress(CategoryEntity category, int activeTasks, int scheduledToday,
                            int done, int percent) {
        this.category = category;
        this.activeTasks = activeTasks;
        this.scheduledToday = scheduledToday;
        this.done = done;
        this.percent = percent;
    }
}

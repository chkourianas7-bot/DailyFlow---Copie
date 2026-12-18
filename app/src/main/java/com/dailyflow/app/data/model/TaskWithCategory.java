package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;

import java.time.LocalDate;

/**
 * A task definition together with the category and the status for a concrete date.
 */
public class TaskWithCategory {

    public final TaskEntity task;
    public final CategoryEntity category;
    public final String status;
    public final LocalDate displayDate;
    public final boolean overdue;
    public final boolean scheduledToday;
    public final int subtaskDone;
    public final int subtaskTotal;

    public TaskWithCategory(TaskEntity task, CategoryEntity category, String status,
                            LocalDate displayDate, boolean overdue, boolean scheduledToday) {
        this(task, category, status, displayDate, overdue, scheduledToday, 0, 0);
    }

    public TaskWithCategory(TaskEntity task, CategoryEntity category, String status,
                            LocalDate displayDate, boolean overdue, boolean scheduledToday,
                            int subtaskDone, int subtaskTotal) {
        this.task = task;
        this.category = category;
        this.status = status;
        this.displayDate = displayDate;
        this.overdue = overdue;
        this.scheduledToday = scheduledToday;
        this.subtaskDone = subtaskDone;
        this.subtaskTotal = subtaskTotal;
    }

    public String categoryName() {
        return category == null ? "Uncategorized" : category.name;
    }

    public boolean isDone() {
        return TaskEntity.STATUS_DONE.equals(status);
    }
}

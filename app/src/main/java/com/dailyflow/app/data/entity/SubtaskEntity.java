package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A checklist item inside a task. Cascades with the parent task so deleting a
 * task can never leave orphaned rows behind.
 */
@Entity(
        tableName = "subtasks",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index("taskId")}
)
public class SubtaskEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    @NonNull
    public String title = "";

    public boolean isDone;

    public int sortOrder;

    public SubtaskEntity() {
    }

    public SubtaskEntity(long taskId, @NonNull String title, boolean isDone, int sortOrder) {
        this.taskId = taskId;
        this.title = title;
        this.isDone = isDone;
        this.sortOrder = sortOrder;
    }
}

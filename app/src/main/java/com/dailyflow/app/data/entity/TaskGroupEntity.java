package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * A user-created task group used for routing. A routed task keeps its category and its
 * place in the normal system is suspended: it is excluded from Today, Tasks, daily goals,
 * completion progress and normal task counts, and instead lives only inside its group.
 *
 * Groups are a separate organisational layer from {@link CategoryEntity}: routing does not
 * change the task's category, and deleting a group never silently deletes its tasks.
 */
@Entity(tableName = "task_groups")
public class TaskGroupEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String name = "";

    /** Hex colour string, for example "#2F6B4F". */
    @NonNull
    @ColumnInfo(name = "color")
    public String color = "#2F6B4F";

    /** Icon key resolved by IconUtils. */
    @NonNull
    public String icon = "group";

    public int position = 0;

    @NonNull
    @ColumnInfo(name = "created_at")
    public String createdAt = "";

    public TaskGroupEntity() {
    }

    public TaskGroupEntity(@NonNull String name, @NonNull String color,
                           @NonNull String icon, int position, @NonNull String createdAt) {
        this.name = name;
        this.color = color;
        this.icon = icon;
        this.position = position;
        this.createdAt = createdAt;
    }
}

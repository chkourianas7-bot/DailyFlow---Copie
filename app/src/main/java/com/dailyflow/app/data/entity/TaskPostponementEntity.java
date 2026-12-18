package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Append-only record of a postponement. Do Later writes a {@link #KIND_REMINDER}
 * row and never changes the task's original deadline.
 */
@Entity(
        tableName = "task_postponements",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("taskId"),
                @Index("occurrenceDate")
        }
)
public class TaskPostponementEntity {

    public static final String KIND_REMINDER = "REMINDER";
    public static final String KIND_DEADLINE = "DEADLINE";
    public static final String KIND_OCCURRENCE = "OCCURRENCE";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String occurrenceDate = "";

    /** REMINDER, DEADLINE or OCCURRENCE. */
    @NonNull
    public String kind = KIND_REMINDER;

    /** Original reminder/deadline/occurrence value. */
    @NonNull
    public String fromAt = "";

    /** New time or date value. */
    @NonNull
    public String toAt = "";

    @NonNull
    public String reasonCode = "";

    @NonNull
    public String reasonText = "";

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    public TaskPostponementEntity() {
    }
}

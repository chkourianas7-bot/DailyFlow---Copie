package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Optional typed note attached to a task occurrence or to the task as a whole when
 * {@link #occurrenceDate} is empty.
 */
@Entity(
        tableName = "task_notes",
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
public class TaskNoteEntity {

    public static final String TYPE_PROGRESS = "PROGRESS";
    public static final String TYPE_BLOCKER = "BLOCKER";
    public static final String TYPE_IMPORTANT = "IMPORTANT";
    public static final String TYPE_DELAY_REASON = "DELAY_REASON";
    public static final String TYPE_NEXT_ACTION = "NEXT_ACTION";
    public static final String TYPE_COMPLETION = "COMPLETION";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd, empty for a task-wide note. */
    @NonNull
    public String occurrenceDate = "";

    /** One of the TYPE_ constants above. */
    @NonNull
    public String type = TYPE_PROGRESS;

    @NonNull
    public String content = "";

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    /** ISO local date-time. */
    @NonNull
    public String updatedAt = "";

    public TaskNoteEntity() {
    }
}

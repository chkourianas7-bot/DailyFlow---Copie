package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * The user's answer to the overdue question for one occurrence. The unique
 * (taskId, occurrenceDate) index is how the app remembers that it already asked and
 * avoids forcing the same question twice.
 */
@Entity(
        tableName = "task_overdue_reviews",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index(value = {"taskId", "occurrenceDate"}, unique = true)
        }
)
public class TaskOverdueReviewEntity {

    public static final String ACTION_RESCHEDULE = "RESCHEDULE";
    public static final String ACTION_BREAK_DOWN = "BREAK_DOWN";
    public static final String ACTION_CHANGE_PRIORITY = "CHANGE_PRIORITY";
    public static final String ACTION_KEEP_OVERDUE = "KEEP_OVERDUE";
    public static final String ACTION_CANCEL = "CANCEL";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String occurrenceDate = "";

    /** ISO local date-time when the question was first shown. */
    @NonNull
    public String promptedAt = "";

    @NonNull
    public String reasonCode = "";

    @NonNull
    public String explanation = "";

    /** RESCHEDULE, BREAK_DOWN, CHANGE_PRIORITY, KEEP_OVERDUE or CANCEL. */
    @NonNull
    public String action = ACTION_KEEP_OVERDUE;

    /** ISO local date-time when the user decided. */
    @NonNull
    public String decidedAt = "";

    public TaskOverdueReviewEntity() {
    }
}

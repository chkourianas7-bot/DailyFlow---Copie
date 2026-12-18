package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Per-day completion state. The unique (taskId, date) index guarantees that a task
 * can have only one record for any given date.
 *
 * <p>This row is also the authoritative lifecycle state for one occurrence: one-time
 * tasks use a single row, recurring tasks keep one row per scheduled day. The task's
 * own status field only mirrors the most recently touched occurrence.</p>
 */
@Entity(
        tableName = "task_completions",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index(value = {"taskId", "date"}, unique = true),
                @Index("date")
        }
)
public class TaskCompletionEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String date = "";

    /** TODO, IN_PROGRESS, PAUSED, DONE, CANCELLED or SKIPPED. */
    @NonNull
    public String status = TaskEntity.STATUS_TODO;

    /** ISO local date-time, empty when the task has not been completed. */
    @NonNull
    public String completedAt = "";

    /** ISO local date-time of the first start for this occurrence. */
    @NonNull
    public String startedAt = "";

    /** ISO local date-time of the most recent pause. */
    @NonNull
    public String pausedAt = "";

    /** ISO local date-time of the cancellation. */
    @NonNull
    public String cancelledAt = "";

    /** ISO local date-time of the most recent reopen. */
    @NonNull
    public String reopenedAt = "";

    /** ISO local date-time when the overdue question was shown. */
    @NonNull
    public String overduePromptedAt = "";

    /** Snapshot of the task estimate for this occurrence; 0 falls back to the task. */
    public int estimatedMinutes;

    /** Optional "what to do next" hint for unfinished work. */
    @NonNull
    public String nextAction = "";

    public TaskCompletionEntity() {
    }

    public TaskCompletionEntity(long taskId, @NonNull String date,
                                @NonNull String status, @NonNull String completedAt) {
        this.taskId = taskId;
        this.date = date;
        this.status = status;
        this.completedAt = completedAt;
    }
}

package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * The definition of a task or habit. Completion state for a specific day lives in
 * {@link TaskCompletionEntity}, which keeps recurring history intact.
 */
@Entity(
        tableName = "tasks",
        foreignKeys = @ForeignKey(
                entity = CategoryEntity.class,
                parentColumns = "id",
                childColumns = "categoryId",
                onDelete = ForeignKey.RESTRICT
        ),
        indices = {
                @Index("categoryId"),
                @Index("isArchived"),
                @Index("status"),
                @Index("readingBookId"),
                @Index("groupId")
        }
)
public class TaskEntity {

    public static final String TYPE_ONE_TIME = "ONE_TIME";
    public static final String TYPE_RECURRING = "RECURRING";

    public static final String STATUS_TODO = "TODO";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_CANCELLED = "CANCELLED";
    /** Completion-only state: the occurrence was deliberately skipped for one day. */
    public static final String STATUS_SKIPPED = "SKIPPED";

    public static final String PRIORITY_LOW = "LOW";
    public static final String PRIORITY_NORMAL = "NORMAL";
    public static final String PRIORITY_HIGH = "HIGH";

    public static final String REMINDER_NONE = "NONE";
    public static final String REMINDER_NOTIFICATION = "NOTIFICATION";
    public static final String REMINDER_ALARM = "ALARM";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long categoryId;

    @NonNull
    public String title = "";

    @NonNull
    public String description = "";

    /** ONE_TIME or RECURRING. */
    @NonNull
    public String taskType = TYPE_ONE_TIME;

    /** Latest known status, kept in sync with today's completion record. */
    @NonNull
    public String status = STATUS_TODO;

    /** NONE, DAILY, WEEKDAYS, WEEKENDS, WEEKLY, or DAYS:MONDAY,TUESDAY... */
    @NonNull
    public String repeatRule = "NONE";

    public boolean reminderEnabled;

    /** HH:mm, or null when no reminder is configured. */
    public String reminderTime;

    /** NONE, NOTIFICATION or ALARM. */
    @NonNull
    public String reminderType = REMINDER_NONE;

    /** Empty = use the default. "silent", a content:// URI, or a built-in key. */
    @NonNull
    public String alarmSound = "";

    /** Empty = use the default. "silent", a content:// URI, or a built-in key. */
    @NonNull
    public String notificationSound = "";

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String startDate = "";

    /** ISO yyyy-MM-dd, optional. */
    public String dueDate;

    /** First due date ever set for this task; never overwritten. ISO yyyy-MM-dd. */
    public String originalDueDate;

    /** Planned working duration in minutes; 0 means the user did not set one. */
    public int estimatedMinutes;

    /** Optional free-text project used only for grouping time reports. */
    @NonNull
    public String project = "";

    /** LOW, NORMAL or HIGH. */
    @NonNull
    public String priority = PRIORITY_NORMAL;

    /**
     * ISO yyyy-MM-dd resume date. Days before this date are paused: they are not
     * counted as scheduled and therefore never as missed. Null = not paused.
     */
    public String pausedUntil;

    /** Optional reading-tracker link; 0 means the task is not tied to a book. */
    public long readingBookId;

    /**
     * Id of the task group this task is routed into, or null when the task is part of the
     * normal task/daily-goal system. Routed tasks are excluded from Today, Tasks, daily
     * goals, completion progress and normal task counts; they live only inside their group.
     */
    @ColumnInfo(name = "group_id")
    public Long groupId;

    public boolean isFavorite;

    public boolean isArchived;

    @NonNull
    public String createdAt = "";

    /** Editor-only checklist rows; persisted through SubtaskDao, not a task column. */
    @Ignore
    public java.util.List<SubtaskEntity> subtasks;

    public TaskEntity() {
    }

    public boolean isRecurring() {
        return TYPE_RECURRING.equals(taskType);
    }
}

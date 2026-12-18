package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Delivery audit for reminders and the source of one-off Do Later reminders.
 * The recurring schedule itself still lives on the task row.
 */
@Entity(
        tableName = "task_reminders",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("taskId"),
                @Index("occurrenceDate"),
                @Index("triggerAtEpochMillis"),
                @Index("status")
        }
)
public class TaskReminderEntity {

    public static final String REMINDER_NOTIFICATION = "NOTIFICATION";
    public static final String REMINDER_ALARM = "ALARM";

    public static final String STATUS_SCHEDULED = "SCHEDULED";
    public static final String STATUS_DELIVERED = "DELIVERED";
    public static final String STATUS_DISMISSED = "DISMISSED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    public static final String SOURCE_DEFAULT = "DEFAULT";
    public static final String SOURCE_DO_LATER = "DO_LATER";
    public static final String SOURCE_OVERDUE = "OVERDUE";
    public static final String SOURCE_ALARM_SNOOZE = "ALARM_SNOOZE";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String occurrenceDate = "";

    /** Exact delivery moment in wall-clock milliseconds. */
    public long triggerAtEpochMillis;

    /** NOTIFICATION or ALARM. */
    @NonNull
    public String reminderType = REMINDER_NOTIFICATION;

    /** SCHEDULED, DELIVERED, DISMISSED or CANCELLED. */
    @NonNull
    public String status = STATUS_SCHEDULED;

    /** DEFAULT, DO_LATER, OVERDUE or ALARM_SNOOZE. */
    @NonNull
    public String source = SOURCE_DEFAULT;

    @NonNull
    public String reasonCode = "";

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    /** ISO local date-time. */
    @NonNull
    public String updatedAt = "";

    public TaskReminderEntity() {
    }
}

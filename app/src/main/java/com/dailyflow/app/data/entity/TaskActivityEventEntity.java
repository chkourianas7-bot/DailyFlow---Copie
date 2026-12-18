package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Immutable activity timeline entry. Rows are only appended, never edited, so the
 * task history stays auditable even after a later status change.
 */
@Entity(
        tableName = "task_activity_events",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("taskId"),
                @Index("occurrenceDate"),
                @Index("createdAt")
        }
)
public class TaskActivityEventEntity {

    public static final String TYPE_CREATED = "CREATED";
    public static final String TYPE_STARTED = "STARTED";
    public static final String TYPE_PAUSED = "PAUSED";
    public static final String TYPE_RESUMED = "RESUMED";
    public static final String TYPE_COMPLETED = "COMPLETED";
    public static final String TYPE_CANCELLED = "CANCELLED";
    public static final String TYPE_REOPENED = "REOPENED";
    public static final String TYPE_SKIPPED = "SKIPPED";
    public static final String TYPE_POSTPONED = "POSTPONED";
    public static final String TYPE_DEADLINE_CHANGED = "DEADLINE_CHANGED";
    public static final String TYPE_NOTE_ADDED = "NOTE_ADDED";
    public static final String TYPE_SESSION_CORRECTED = "SESSION_CORRECTED";
    public static final String TYPE_OVERDUE_REVIEWED = "OVERDUE_REVIEWED";
    public static final String TYPE_REMINDER_DISMISSED = "REMINDER_DISMISSED";

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd, empty for a task-wide event. */
    @NonNull
    public String occurrenceDate = "";

    /** One of the TYPE_ constants above. */
    @NonNull
    public String type = "";

    @NonNull
    public String fromStatus = "";

    @NonNull
    public String toStatus = "";

    @NonNull
    public String reasonCode = "";

    @NonNull
    public String reasonText = "";

    /** 0 when the event is not tied to a tracked session. */
    public long sessionId;

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    public TaskActivityEventEntity() {
    }
}

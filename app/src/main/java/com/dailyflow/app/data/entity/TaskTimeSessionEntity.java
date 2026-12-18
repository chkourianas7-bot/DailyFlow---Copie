package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One tracked working session for a task occurrence.
 *
 * <p>The unique index on {@link #activeSlot} is the database-level guarantee that only
 * one session can be running at a time: running rows store {@code 1}, closed rows store
 * {@code NULL}, and SQLite allows many {@code NULL} values but only one {@code 1}.</p>
 *
 * <p>Closed history is never rewritten. A correction marks the original
 * {@link #STATE_CORRECTED} and inserts a replacement row linked back through
 * {@link #correctedSessionId}. Recovered sessions are {@link #STATE_INTERRUPTED} and
 * contribute no working time until the user reviews them.</p>
 */
@Entity(
        tableName = "task_time_sessions",
        foreignKeys = @ForeignKey(
                entity = TaskEntity.class,
                parentColumns = "id",
                childColumns = "taskId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("taskId"),
                @Index("occurrenceDate"),
                @Index("startedAtEpochMillis"),
                @Index("state"),
                @Index(value = {"activeSlot"}, unique = true)
        }
)
public class TaskTimeSessionEntity {

    public static final String STATE_RUNNING = "RUNNING";
    public static final String STATE_CLOSED = "CLOSED";
    public static final String STATE_CORRECTED = "CORRECTED";
    public static final String STATE_INTERRUPTED = "INTERRUPTED";

    public static final String SOURCE_AUTO = "AUTO";
    public static final String SOURCE_MANUAL = "MANUAL";
    public static final String SOURCE_CORRECTION = "CORRECTION";

    /** The only non-null value the unique active-slot index accepts. */
    public static final Integer ACTIVE_SLOT = 1;

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long taskId;

    /** ISO yyyy-MM-dd of the occurrence the session belongs to. */
    @NonNull
    public String occurrenceDate = "";

    /** Wall-clock start. */
    public long startedAtEpochMillis;

    /** Wall-clock end; 0 while running. */
    public long endedAtEpochMillis;

    /** Cached closed duration in seconds; 0 while running or interrupted. */
    public long durationSeconds;

    /** RUNNING, CLOSED, CORRECTED or INTERRUPTED. */
    @NonNull
    public String state = STATE_RUNNING;

    /** 1 only while running, otherwise null. */
    @Nullable
    public Integer activeSlot = ACTIVE_SLOT;

    /** AUTO, MANUAL or CORRECTION. */
    @NonNull
    public String source = SOURCE_AUTO;

    /** Device boot count recorded when the session started. */
    public int bootCount;

    /** On a CORRECTION row: the original session it replaces. */
    public long correctedSessionId;

    /** On a CORRECTED original: the replacement row created for it. */
    public long supersededBySessionId;

    @NonNull
    public String note = "";

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    public TaskTimeSessionEntity() {
    }

    public static TaskTimeSessionEntity running(long taskId, @NonNull String occurrenceDate,
                                                long startedAtEpochMillis, int bootCount) {
        TaskTimeSessionEntity session = new TaskTimeSessionEntity();
        session.taskId = taskId;
        session.occurrenceDate = occurrenceDate;
        session.startedAtEpochMillis = startedAtEpochMillis;
        session.endedAtEpochMillis = 0L;
        session.durationSeconds = 0L;
        session.state = STATE_RUNNING;
        session.activeSlot = ACTIVE_SLOT;
        session.source = SOURCE_AUTO;
        session.bootCount = bootCount;
        return session;
    }

    public static TaskTimeSessionEntity closed(long taskId, @NonNull String occurrenceDate,
                                               long startedAtEpochMillis,
                                               long endedAtEpochMillis,
                                               @NonNull String source, int bootCount) {
        TaskTimeSessionEntity session = new TaskTimeSessionEntity();
        session.taskId = taskId;
        session.occurrenceDate = occurrenceDate;
        session.startedAtEpochMillis = startedAtEpochMillis;
        session.endedAtEpochMillis = endedAtEpochMillis;
        session.durationSeconds = Math.max(0L, (endedAtEpochMillis - startedAtEpochMillis) / 1000L);
        session.state = STATE_CLOSED;
        session.activeSlot = null;
        session.source = source;
        session.bootCount = bootCount;
        return session;
    }

    public boolean isRunning() {
        return STATE_RUNNING.equals(state) && activeSlot != null;
    }
}

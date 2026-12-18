package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

/** Snapshot of the single running timer, ready for the Home card. */
public final class ActiveTimer {

    public final long sessionId;
    public final long taskId;
    public final String taskTitle;
    public final String nextAction;
    public final long startedAtEpochMillis;
    /** Elapsed duration supplied by a monotonic clock, not recalculated from the wall clock. */
    public final long elapsedMillis;
    public final String occurrenceDate;

    public ActiveTimer(long sessionId, long taskId, String taskTitle, String nextAction,
                       long startedAtEpochMillis, long elapsedMillis,
                       String occurrenceDate) {
        this.sessionId = sessionId;
        this.taskId = taskId;
        this.taskTitle = taskTitle == null ? "" : taskTitle;
        this.nextAction = nextAction == null ? "" : nextAction;
        this.startedAtEpochMillis = startedAtEpochMillis;
        this.elapsedMillis = Math.max(0L, elapsedMillis);
        this.occurrenceDate = occurrenceDate == null ? "" : occurrenceDate;
    }

    public static ActiveTimer from(TaskTimeSessionEntity session, TaskEntity task,
                                   String nextAction, long elapsedMillis) {
        if (session == null || task == null) {
            return null;
        }
        return new ActiveTimer(session.id, task.id, task.title, nextAction,
                session.startedAtEpochMillis, elapsedMillis, session.occurrenceDate);
    }
}

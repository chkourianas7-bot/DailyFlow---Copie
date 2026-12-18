package com.dailyflow.app.data.model;

/**
 * Result of a lifecycle command. A conflict carries the task that currently owns the
 * single active timer so the UI can offer to pause it before starting another one.
 */
public final class LifecycleResult {

    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_CONFLICT = "CONFLICT";
    public static final String OUTCOME_NOT_FOUND = "NOT_FOUND";
    public static final String OUTCOME_INVALID = "INVALID";
    public static final String OUTCOME_NO_ACTIVE_SESSION = "NO_ACTIVE_SESSION";

    public final String outcome;
    public final long taskId;
    public final long activeTaskId;
    public final String activeTaskTitle;
    public final String message;

    private LifecycleResult(String outcome, long taskId, long activeTaskId,
                            String activeTaskTitle, String message) {
        this.outcome = outcome;
        this.taskId = taskId;
        this.activeTaskId = activeTaskId;
        this.activeTaskTitle = activeTaskTitle == null ? "" : activeTaskTitle;
        this.message = message == null ? "" : message;
    }

    public static LifecycleResult success(long taskId) {
        return new LifecycleResult(OUTCOME_SUCCESS, taskId, 0L, "", "");
    }

    public static LifecycleResult conflict(long taskId, long activeTaskId,
                                           String activeTaskTitle) {
        return new LifecycleResult(OUTCOME_CONFLICT, taskId, activeTaskId,
                activeTaskTitle, "");
    }

    public static LifecycleResult notFound(long taskId) {
        return new LifecycleResult(OUTCOME_NOT_FOUND, taskId, 0L, "", "");
    }

    public static LifecycleResult invalid(long taskId, String message) {
        return new LifecycleResult(OUTCOME_INVALID, taskId, 0L, "", message);
    }

    public static LifecycleResult noActiveSession(long taskId) {
        return new LifecycleResult(OUTCOME_NO_ACTIVE_SESSION, taskId, 0L, "", "");
    }

    public boolean isSuccess() {
        return OUTCOME_SUCCESS.equals(outcome);
    }
}

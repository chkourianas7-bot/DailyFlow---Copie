package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.TaskEntity;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure task-lifecycle rules: allowed transitions, the actions available for a status,
 * terminal states and overdue derivation. No Android or database types are involved, so
 * the same rules can be tested directly and reused by the repository and the UI.
 *
 * <p>{@code SKIPPED} remains a distinct occurrence state and is not the same as
 * {@code CANCELLED}. {@code REOPEN} always returns to {@code TODO}; clearing the stored
 * terminal timestamp is the repository's job.</p>
 */
public final class TaskLifecycleRules {

    public static final String ACTION_START = "START";
    public static final String ACTION_PAUSE = "PAUSE";
    public static final String ACTION_RESUME = "RESUME";
    public static final String ACTION_COMPLETE = "COMPLETE";
    public static final String ACTION_CANCEL = "CANCEL";
    public static final String ACTION_REOPEN = "REOPEN";
    public static final String ACTION_SKIP = "SKIP";

    private static final List<String> TODO_ACTIONS = Collections.unmodifiableList(
            Arrays.asList(ACTION_START, ACTION_COMPLETE, ACTION_CANCEL, ACTION_SKIP));
    private static final List<String> IN_PROGRESS_ACTIONS = Collections.unmodifiableList(
            Arrays.asList(ACTION_PAUSE, ACTION_COMPLETE, ACTION_CANCEL));
    private static final List<String> PAUSED_ACTIONS = Collections.unmodifiableList(
            Arrays.asList(ACTION_RESUME, ACTION_COMPLETE, ACTION_CANCEL));
    private static final List<String> TERMINAL_ACTIONS = Collections.singletonList(ACTION_REOPEN);

    private TaskLifecycleRules() {
    }

    /**
     * Returns the status the occurrence moves to, or {@code null} when the transition is
     * not allowed.
     *
     * <p>{@code SKIP} is allowed from every open state. It is occurrence-level rather than
     * a lifecycle stage, because the existing "skip today" action must keep working on an
     * in-progress or paused occurrence. The repository closes any running session when it
     * applies a skip.</p>
     */
    public static String statusAfter(String from, String action) {
        String status = knownStatus(from);
        if (status == null || action == null) {
            return null;
        }
        switch (status) {
            case TaskEntity.STATUS_TODO:
                if (ACTION_START.equals(action)) {
                    return TaskEntity.STATUS_IN_PROGRESS;
                }
                if (ACTION_COMPLETE.equals(action)) {
                    return TaskEntity.STATUS_DONE;
                }
                if (ACTION_CANCEL.equals(action)) {
                    return TaskEntity.STATUS_CANCELLED;
                }
                if (ACTION_SKIP.equals(action)) {
                    return TaskEntity.STATUS_SKIPPED;
                }
                return null;
            case TaskEntity.STATUS_IN_PROGRESS:
                if (ACTION_PAUSE.equals(action)) {
                    return TaskEntity.STATUS_PAUSED;
                }
                if (ACTION_COMPLETE.equals(action)) {
                    return TaskEntity.STATUS_DONE;
                }
                if (ACTION_CANCEL.equals(action)) {
                    return TaskEntity.STATUS_CANCELLED;
                }
                if (ACTION_SKIP.equals(action)) {
                    return TaskEntity.STATUS_SKIPPED;
                }
                return null;
            case TaskEntity.STATUS_PAUSED:
                if (ACTION_RESUME.equals(action)) {
                    return TaskEntity.STATUS_IN_PROGRESS;
                }
                if (ACTION_COMPLETE.equals(action)) {
                    return TaskEntity.STATUS_DONE;
                }
                if (ACTION_CANCEL.equals(action)) {
                    return TaskEntity.STATUS_CANCELLED;
                }
                if (ACTION_SKIP.equals(action)) {
                    return TaskEntity.STATUS_SKIPPED;
                }
                return null;
            case TaskEntity.STATUS_DONE:
            case TaskEntity.STATUS_CANCELLED:
            case TaskEntity.STATUS_SKIPPED:
                return ACTION_REOPEN.equals(action) ? TaskEntity.STATUS_TODO : null;
            default:
                return null;
        }
    }

    public static boolean canTransition(String from, String action) {
        return statusAfter(from, action) != null;
    }

    /**
     * Primary actions shown for a status. {@code SKIP} is deliberately not repeated here
     * for in-progress/paused tasks; it remains available through the existing "Skip today"
     * overflow action, while this list drives the primary card/notification actions.
     */
    public static List<String> actionsFor(String status) {
        String known = knownStatus(status);
        if (known == null) {
            return Collections.emptyList();
        }
        switch (known) {
            case TaskEntity.STATUS_TODO:
                return TODO_ACTIONS;
            case TaskEntity.STATUS_IN_PROGRESS:
                return IN_PROGRESS_ACTIONS;
            case TaskEntity.STATUS_PAUSED:
                return PAUSED_ACTIONS;
            case TaskEntity.STATUS_DONE:
            case TaskEntity.STATUS_CANCELLED:
            case TaskEntity.STATUS_SKIPPED:
                return TERMINAL_ACTIONS;
            default:
                return Collections.emptyList();
        }
    }

    /** DONE, CANCELLED and SKIPPED are terminal until reopened. */
    public static boolean isTerminal(String status) {
        return TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status);
    }

    /**
     * An occurrence is overdue when it was scheduled in the past and is still open.
     * Overdue is derived, never stored. A paused task can still be overdue for an earlier
     * occurrence: pausing today does not erase yesterday's missed day.
     */
    public static boolean isOverdue(TaskEntity task, String status, LocalDate occurrenceDate,
                                    LocalDate today) {
        if (task == null || occurrenceDate == null || today == null) {
            return false;
        }
        if (isTerminal(status)) {
            return false;
        }
        if (!occurrenceDate.isBefore(today)) {
            return false;
        }
        return ScheduleEngine.isScheduledOn(task, occurrenceDate);
    }

    /**
     * Normalizes a stored status. Null or blank is treated as TODO for read paths;
     * unknown values are rejected so a bad database value cannot unlock an action.
     */
    private static String knownStatus(String status) {
        if (status == null || status.trim().isEmpty()) {
            return TaskEntity.STATUS_TODO;
        }
        String normalized = status.trim();
        if (TaskEntity.STATUS_TODO.equals(normalized)
                || TaskEntity.STATUS_IN_PROGRESS.equals(normalized)
                || TaskEntity.STATUS_PAUSED.equals(normalized)
                || TaskEntity.STATUS_DONE.equals(normalized)
                || TaskEntity.STATUS_CANCELLED.equals(normalized)
                || TaskEntity.STATUS_SKIPPED.equals(normalized)) {
            return normalized;
        }
        return null;
    }
}

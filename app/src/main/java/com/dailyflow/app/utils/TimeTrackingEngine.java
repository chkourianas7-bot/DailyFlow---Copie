package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure duration and aggregation helpers for tracked time.
 *
 * <p>Only {@code RUNNING} and {@code CLOSED} sessions count. {@code INTERRUPTED}
 * sessions represent uncertain time after a reboot and {@code CORRECTED} originals
 * were replaced by a correction row, so both contribute zero. The original rows are
 * never deleted or rewritten, which keeps history auditable.</p>
 */
public final class TimeTrackingEngine {

    public static final String NO_PROJECT = "";

    private TimeTrackingEngine() {
    }

    public static long durationSeconds(long startMillis, long endMillis) {
        return Math.max(0L, (endMillis - startMillis) / 1000L);
    }

    public static long activeElapsedSeconds(long startMillis, long nowMillis) {
        return durationSeconds(startMillis, nowMillis);
    }

    public static long sessionSeconds(TaskTimeSessionEntity session, long nowMillis) {
        if (session == null || !countsTowardTotals(session)) {
            return 0L;
        }
        if (TaskTimeSessionEntity.STATE_RUNNING.equals(session.state)) {
            return activeElapsedSeconds(session.startedAtEpochMillis, nowMillis);
        }
        if (session.durationSeconds > 0L) {
            return session.durationSeconds;
        }
        return durationSeconds(session.startedAtEpochMillis, session.endedAtEpochMillis);
    }

    public static boolean countsTowardTotals(TaskTimeSessionEntity session) {
        if (session == null) {
            return false;
        }
        return TaskTimeSessionEntity.STATE_RUNNING.equals(session.state)
                || TaskTimeSessionEntity.STATE_CLOSED.equals(session.state);
    }

    public static long totalSeconds(List<TaskTimeSessionEntity> sessions, long nowMillis) {
        long total = 0L;
        if (sessions != null) {
            for (TaskTimeSessionEntity session : sessions) {
                total += sessionSeconds(session, nowMillis);
            }
        }
        return total;
    }

    public static Map<Long, Long> secondsByTask(List<TaskTimeSessionEntity> sessions,
                                                 long nowMillis) {
        Map<Long, Long> result = new HashMap<>();
        if (sessions != null) {
            for (TaskTimeSessionEntity session : sessions) {
                long seconds = sessionSeconds(session, nowMillis);
                if (seconds <= 0L) {
                    continue;
                }
                result.merge(session.taskId, seconds, Long::sum);
            }
        }
        return result;
    }

    public static Map<Long, Long> secondsByCategory(List<TaskTimeSessionEntity> sessions,
                                                     Map<Long, Long> categoryByTask,
                                                     long nowMillis) {
        Map<Long, Long> result = new HashMap<>();
        if (sessions == null || categoryByTask == null) {
            return result;
        }
        for (TaskTimeSessionEntity session : sessions) {
            long seconds = sessionSeconds(session, nowMillis);
            if (seconds <= 0L) {
                continue;
            }
            Long categoryId = categoryByTask.get(session.taskId);
            if (categoryId != null) {
                result.merge(categoryId, seconds, Long::sum);
            }
        }
        return result;
    }

    public static Map<String, Long> secondsByProject(List<TaskTimeSessionEntity> sessions,
                                                      Map<Long, String> projectByTask,
                                                      long nowMillis) {
        Map<String, Long> result = new HashMap<>();
        if (sessions == null || projectByTask == null) {
            return result;
        }
        for (TaskTimeSessionEntity session : sessions) {
            long seconds = sessionSeconds(session, nowMillis);
            if (seconds <= 0L) {
                continue;
            }
            String project = projectByTask.get(session.taskId);
            if (project == null || project.trim().isEmpty()) {
                project = NO_PROJECT;
            }
            result.merge(project, seconds, Long::sum);
        }
        return result;
    }

    /** Splits every counted session across local clock-hour boundaries. */
    public static long[] hourBuckets(List<TaskTimeSessionEntity> sessions, long nowMillis) {
        return hourBuckets(sessions, nowMillis, ZoneId.systemDefault());
    }

    /**
     * Zone-injected variant so tests and reports can be deterministic. Sessions that
     * span midnight are attributed to the hour they actually occupy on each side.
     */
    public static long[] hourBuckets(List<TaskTimeSessionEntity> sessions, long nowMillis,
                                     ZoneId zone) {
        long[] millis = new long[24];
        if (sessions == null || zone == null) {
            return millis;
        }
        for (TaskTimeSessionEntity session : sessions) {
            if (!countsTowardTotals(session)) {
                continue;
            }
            long start = session.startedAtEpochMillis;
            long end = TaskTimeSessionEntity.STATE_RUNNING.equals(session.state)
                    ? Math.max(start, nowMillis)
                    : session.endedAtEpochMillis;
            if (end <= start) {
                continue;
            }
            long cursor = start;
            while (cursor < end) {
                ZonedDateTime zoned = Instant.ofEpochMilli(cursor).atZone(zone);
                ZonedDateTime nextHour = zoned.truncatedTo(ChronoUnit.HOURS).plusHours(1);
                long boundary = Math.min(end, nextHour.toInstant().toEpochMilli());
                if (boundary <= cursor) {
                    boundary = end;
                }
                millis[zoned.getHour()] += boundary - cursor;
                cursor = boundary;
            }
        }
        long[] seconds = new long[24];
        for (int i = 0; i < millis.length; i++) {
            seconds[i] = millis[i] / 1000L;
        }
        return seconds;
    }

    public static String formatDuration(long seconds) {
        long totalMinutes = Math.max(0L, seconds) / 60L;
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours <= 0L) {
            return minutes + "m";
        }
        if (minutes == 0L) {
            return hours + "h";
        }
        return String.format(Locale.US, "%dh %02dm", hours, minutes);
    }
}

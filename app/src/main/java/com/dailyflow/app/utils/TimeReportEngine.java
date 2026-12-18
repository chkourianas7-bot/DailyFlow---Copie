package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.TimeReport;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure building blocks for the Time Report screen.
 *
 * <p>A session belongs to the local occurrence date stored on it, so a later phone
 * timezone change never moves recorded history. Only sessions for which
 * {@link TimeTrackingEngine#countsTowardTotals} is true are included; interrupted and
 * superseded sessions stay excluded until they are reviewed or corrected.</p>
 */
public final class TimeReportEngine {

    private TimeReportEngine() {
    }

    public static TimeReport build(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                   List<TaskTimeSessionEntity> sessions,
                                   List<TaskCompletionEntity> completions,
                                   LocalDate rangeStart, LocalDate rangeEnd, long nowMillis) {
        return build(tasks, categories, sessions, completions,
                rangeStart, rangeEnd, nowMillis, ZoneId.systemDefault());
    }

    /**
     * Zone-injected variant used by tests and by callers that want hour buckets in a
     * specific zone. It only affects hour buckets and legacy rows whose occurrence date
     * is blank.
     */
    public static TimeReport build(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                   List<TaskTimeSessionEntity> sessions,
                                   List<TaskCompletionEntity> completions,
                                   LocalDate rangeStart, LocalDate rangeEnd, long nowMillis,
                                   ZoneId zone) {
        ZoneId reportZone = zone == null ? ZoneId.systemDefault() : zone;
        LocalDate start = rangeStart == null ? LocalDate.now(reportZone) : rangeStart;
        LocalDate end = rangeEnd == null ? start : rangeEnd;
        if (end.isBefore(start)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }

        Map<Long, TaskEntity> taskById = indexTasks(tasks);
        Map<Long, CategoryEntity> categoryById = indexCategories(categories);
        List<TaskTimeSessionEntity> selected = new ArrayList<>();
        Map<Long, Long> secondsByTask = new LinkedHashMap<>();
        Map<Long, Long> closedSecondsByTask = new HashMap<>();
        long totalSeconds = 0L;
        long automaticSeconds = 0L;
        long manualSeconds = 0L;

        for (TaskTimeSessionEntity session : safe(sessions)) {
            if (!TimeTrackingEngine.countsTowardTotals(session)) {
                continue;
            }
            LocalDate date = sessionDate(session, reportZone);
            if (date == null || date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            long seconds = TimeTrackingEngine.sessionSeconds(session, nowMillis);
            if (seconds <= 0L) {
                continue;
            }
            selected.add(session);
            totalSeconds += seconds;
            secondsByTask.merge(session.taskId, seconds, Long::sum);
            if (TaskTimeSessionEntity.SOURCE_MANUAL.equals(session.source)) {
                manualSeconds += seconds;
            } else {
                automaticSeconds += seconds;
            }
            if (TaskTimeSessionEntity.STATE_CLOSED.equals(session.state)) {
                closedSecondsByTask.merge(session.taskId, seconds, Long::sum);
            }
        }

        List<TimeReport.TaskTime> byTask = buildTaskRows(secondsByTask, taskById);
        List<TimeReport.CategoryTime> byCategory = buildCategoryRows(
                selected, taskById, categoryById, nowMillis);
        List<TimeReport.ProjectTime> byProject = buildProjectRows(selected, taskById, nowMillis);
        List<TimeReport.PlannedVsActual> plannedVsActual = buildPlannedVsActual(
                byTask, taskById, completions, start, end);
        List<TimeReport.SimilarTaskAverage> similarAverages = buildSimilarAverages(
                byTask, tasks, closedSecondsByTask);
        long[] hourBuckets = TimeTrackingEngine.hourBuckets(selected, nowMillis, reportZone);
        List<TimeReport.TaskTime> untracked = buildUntracked(
                tasks, completions, secondsByTask, start, end);

        return new TimeReport(start, end, totalSeconds, byTask, byCategory, byProject,
                plannedVsActual, similarAverages, hourBuckets,
                automaticSeconds, manualSeconds, untracked);
    }

    private static LocalDate sessionDate(TaskTimeSessionEntity session, ZoneId zone) {
        String raw = session.occurrenceDate;
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                return LocalDate.parse(raw.trim());
            } catch (DateTimeParseException ignored) {
                // Fall through to the start timestamp for malformed legacy rows.
            }
        }
        if (session.startedAtEpochMillis > 0L) {
            return Instant.ofEpochMilli(session.startedAtEpochMillis)
                    .atZone(zone).toLocalDate();
        }
        return null;
    }

    private static List<TimeReport.TaskTime> buildTaskRows(Map<Long, Long> secondsByTask,
                                                            Map<Long, TaskEntity> taskById) {
        List<TimeReport.TaskTime> rows = new ArrayList<>();
        for (Map.Entry<Long, Long> entry : secondsByTask.entrySet()) {
            TaskEntity task = taskById.get(entry.getKey());
            rows.add(new TimeReport.TaskTime(entry.getKey(),
                    task == null ? "" : task.title, entry.getValue()));
        }
        rows.sort((first, second) -> {
            int bySeconds = Long.compare(second.seconds, first.seconds);
            if (bySeconds != 0) {
                return bySeconds;
            }
            int byTitle = first.taskTitle.compareToIgnoreCase(second.taskTitle);
            if (byTitle != 0) {
                return byTitle;
            }
            return Long.compare(first.taskId, second.taskId);
        });
        return rows;
    }

    private static List<TimeReport.CategoryTime> buildCategoryRows(
            List<TaskTimeSessionEntity> selected, Map<Long, TaskEntity> taskById,
            Map<Long, CategoryEntity> categoryById, long nowMillis) {
        Map<Long, Long> categoryByTask = new HashMap<>();
        for (TaskEntity task : taskById.values()) {
            categoryByTask.put(task.id, task.categoryId);
        }
        Map<Long, Long> seconds = TimeTrackingEngine.secondsByCategory(
                selected, categoryByTask, nowMillis);
        List<TimeReport.CategoryTime> rows = new ArrayList<>();
        for (Map.Entry<Long, Long> entry : seconds.entrySet()) {
            CategoryEntity category = categoryById.get(entry.getKey());
            rows.add(new TimeReport.CategoryTime(entry.getKey(),
                    category == null ? "" : category.name, entry.getValue()));
        }
        rows.sort((first, second) -> {
            int bySeconds = Long.compare(second.seconds, first.seconds);
            if (bySeconds != 0) {
                return bySeconds;
            }
            return Long.compare(first.categoryId, second.categoryId);
        });
        return rows;
    }

    private static List<TimeReport.ProjectTime> buildProjectRows(
            List<TaskTimeSessionEntity> selected, Map<Long, TaskEntity> taskById,
            long nowMillis) {
        Map<Long, String> projectByTask = new HashMap<>();
        for (TaskEntity task : taskById.values()) {
            projectByTask.put(task.id, task.project);
        }
        Map<String, Long> seconds = TimeTrackingEngine.secondsByProject(
                selected, projectByTask, nowMillis);
        List<TimeReport.ProjectTime> rows = new ArrayList<>();
        for (Map.Entry<String, Long> entry : seconds.entrySet()) {
            rows.add(new TimeReport.ProjectTime(entry.getKey(), entry.getValue()));
        }
        rows.sort((first, second) -> {
            int bySeconds = Long.compare(second.seconds, first.seconds);
            if (bySeconds != 0) {
                return bySeconds;
            }
            if (first.project.isEmpty() != second.project.isEmpty()) {
                return first.project.isEmpty() ? 1 : -1;
            }
            return first.project.compareToIgnoreCase(second.project);
        });
        return rows;
    }

    private static List<TimeReport.PlannedVsActual> buildPlannedVsActual(
            List<TimeReport.TaskTime> byTask, Map<Long, TaskEntity> taskById,
            List<TaskCompletionEntity> completions, LocalDate start, LocalDate end) {
        List<TimeReport.PlannedVsActual> rows = new ArrayList<>();
        for (TimeReport.TaskTime row : byTask) {
            TaskEntity task = taskById.get(row.taskId);
            if (task == null) {
                continue;
            }
            long plannedMinutes = plannedMinutes(task, completions, start, end);
            if (plannedMinutes <= 0L) {
                continue;
            }
            long plannedSeconds = plannedMinutes * 60L;
            rows.add(new TimeReport.PlannedVsActual(row.taskId, row.taskTitle,
                    plannedMinutes, row.seconds, row.seconds - plannedSeconds));
        }
        rows.sort((first, second) -> {
            int byActual = Long.compare(second.actualSeconds, first.actualSeconds);
            if (byActual != 0) {
                return byActual;
            }
            int byTitle = first.taskTitle.compareToIgnoreCase(second.taskTitle);
            if (byTitle != 0) {
                return byTitle;
            }
            return Long.compare(first.taskId, second.taskId);
        });
        return rows;
    }

    /**
     * Prefers the per-occurrence estimate snapshot so a later task edit cannot rewrite
     * an old report. Falls back to the task estimate when no snapshot exists.
     */
    private static long plannedMinutes(TaskEntity task, List<TaskCompletionEntity> completions,
                                       LocalDate start, LocalDate end) {
        long snapshot = 0L;
        LocalDate snapshotDate = null;
        for (TaskCompletionEntity completion : safe(completions)) {
            if (completion.taskId != task.id || completion.estimatedMinutes <= 0) {
                continue;
            }
            LocalDate date = parseDate(completion.date);
            if (date == null || date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            if (snapshotDate == null || date.isAfter(snapshotDate)) {
                snapshot = completion.estimatedMinutes;
                snapshotDate = date;
            }
        }
        if (snapshot > 0L) {
            return snapshot;
        }
        return Math.max(0, task.estimatedMinutes);
    }

    private static List<TimeReport.SimilarTaskAverage> buildSimilarAverages(
            List<TimeReport.TaskTime> byTask, List<TaskEntity> tasks,
            Map<Long, Long> closedSecondsByTask) {
        Map<Long, TaskEntity> taskById = indexTasks(tasks);
        List<TimeReport.SimilarTaskAverage> rows = new ArrayList<>();
        for (TimeReport.TaskTime row : byTask) {
            TaskEntity target = taskById.get(row.taskId);
            if (target == null) {
                continue;
            }
            long total = 0L;
            int samples = 0;
            for (TaskEntity other : safe(tasks)) {
                if (other.id == target.id || other.isArchived) {
                    continue;
                }
                if (!isSimilar(target, other)) {
                    continue;
                }
                Long seconds = closedSecondsByTask.get(other.id);
                if (seconds != null && seconds > 0L) {
                    total += seconds;
                    samples++;
                }
            }
            if (samples > 0) {
                rows.add(new TimeReport.SimilarTaskAverage(
                        target.id, total / samples, samples));
            }
        }
        rows.sort((first, second) -> Long.compare(first.taskId, second.taskId));
        return rows;
    }

    private static boolean isSimilar(TaskEntity first, TaskEntity second) {
        if (first.categoryId > 0L && first.categoryId == second.categoryId) {
            return true;
        }
        String project = normalizeProject(first.project);
        return !project.isEmpty() && project.equals(normalizeProject(second.project));
    }

    private static List<TimeReport.TaskTime> buildUntracked(
            List<TaskEntity> tasks, List<TaskCompletionEntity> completions,
            Map<Long, Long> secondsByTask, LocalDate start, LocalDate end) {
        Map<Long, TaskEntity> taskById = indexTasks(tasks);
        Map<Long, TaskEntity> untracked = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (TaskCompletionEntity completion : safe(completions)) {
            LocalDate date = parseDate(completion.date);
            if (date == null || date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            if (TaskEntity.STATUS_CANCELLED.equals(completion.status)
                    || TaskEntity.STATUS_SKIPPED.equals(completion.status)) {
                continue;
            }
            TaskEntity task = taskById.get(completion.taskId);
            if (task == null || task.isArchived) {
                continue;
            }
            Long tracked = secondsByTask.get(task.id);
            if (tracked != null && tracked > 0L) {
                continue;
            }
            if (seen.add(task.id)) {
                untracked.put(task.id, task);
            }
        }
        List<TimeReport.TaskTime> rows = new ArrayList<>();
        for (TaskEntity task : untracked.values()) {
            rows.add(new TimeReport.TaskTime(task.id, task.title, 0L));
        }
        rows.sort((first, second) -> {
            int byTitle = first.taskTitle.compareToIgnoreCase(second.taskTitle);
            if (byTitle != 0) {
                return byTitle;
            }
            return Long.compare(first.taskId, second.taskId);
        });
        return rows;
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static String normalizeProject(String project) {
        return project == null ? "" : project.trim();
    }

    private static Map<Long, TaskEntity> indexTasks(List<TaskEntity> tasks) {
        Map<Long, TaskEntity> index = new HashMap<>();
        for (TaskEntity task : safe(tasks)) {
            index.put(task.id, task);
        }
        return index;
    }

    private static Map<Long, CategoryEntity> indexCategories(List<CategoryEntity> categories) {
        Map<Long, CategoryEntity> index = new HashMap<>();
        for (CategoryEntity category : safe(categories)) {
            index.put(category.id, category);
        }
        return index;
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? Collections.emptyList() : values;
    }
}

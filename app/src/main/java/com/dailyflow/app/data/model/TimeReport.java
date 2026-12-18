package com.dailyflow.app.data.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Immutable snapshot of tracked time for one date range.
 *
 * <p>All durations are already filtered: {@code INTERRUPTED} and superseded
 * {@code CORRECTED} sessions contribute nothing, while running sessions count up to the
 * report's {@code nowMillis}. The report never queries the database, so the UI can build
 * it on a background thread from the rows it already observes.</p>
 */
public final class TimeReport {

    public final LocalDate rangeStart;
    public final LocalDate rangeEnd;
    public final long totalSeconds;
    public final List<TaskTime> byTask;
    public final List<CategoryTime> byCategory;
    public final List<ProjectTime> byProject;
    public final List<PlannedVsActual> plannedVsActual;
    public final List<SimilarTaskAverage> similarAverages;
    /** 24 local-clock buckets; sessions crossing midnight are split. */
    public final long[] hourBuckets;
    public final long automaticSeconds;
    public final long manualSeconds;
    public final List<TaskTime> untrackedTasks;

    public TimeReport(LocalDate rangeStart, LocalDate rangeEnd, long totalSeconds,
                      List<TaskTime> byTask, List<CategoryTime> byCategory,
                      List<ProjectTime> byProject,
                      List<PlannedVsActual> plannedVsActual,
                      List<SimilarTaskAverage> similarAverages, long[] hourBuckets,
                      long automaticSeconds, long manualSeconds,
                      List<TaskTime> untrackedTasks) {
        this.rangeStart = rangeStart;
        this.rangeEnd = rangeEnd;
        this.totalSeconds = totalSeconds;
        this.byTask = byTask;
        this.byCategory = byCategory;
        this.byProject = byProject;
        this.plannedVsActual = plannedVsActual;
        this.similarAverages = similarAverages;
        this.hourBuckets = hourBuckets;
        this.automaticSeconds = automaticSeconds;
        this.manualSeconds = manualSeconds;
        this.untrackedTasks = untrackedTasks;
    }

    /** True when there is neither tracked time nor an untracked occurrence to show. */
    public boolean isEmpty() {
        return totalSeconds == 0L && byTask.isEmpty() && untrackedTasks.isEmpty();
    }

    public static final class TaskTime {

        public final long taskId;
        public final String taskTitle;
        public final long seconds;

        public TaskTime(long taskId, String taskTitle, long seconds) {
            this.taskId = taskId;
            this.taskTitle = taskTitle == null ? "" : taskTitle;
            this.seconds = seconds;
        }
    }

    public static final class CategoryTime {

        public final long categoryId;
        public final String categoryName;
        public final long seconds;

        public CategoryTime(long categoryId, String categoryName, long seconds) {
            this.categoryId = categoryId;
            this.categoryName = categoryName == null ? "" : categoryName;
            this.seconds = seconds;
        }
    }

    public static final class ProjectTime {

        /** Raw project name; empty means "No project" and is localized by the UI. */
        public final String project;
        public final long seconds;

        public ProjectTime(String project, long seconds) {
            this.project = project == null ? "" : project;
            this.seconds = seconds;
        }
    }

    /**
     * Planned seconds come from the occurrence snapshot when available, otherwise from
     * the task estimate. The difference is signed and neutral: negative means faster
     * than planned, positive means longer, zero means on plan.
     */
    public static final class PlannedVsActual {

        public final long taskId;
        public final String taskTitle;
        public final long plannedMinutes;
        public final long actualSeconds;
        public final long differenceSeconds;

        public PlannedVsActual(long taskId, String taskTitle, long plannedMinutes,
                               long actualSeconds, long differenceSeconds) {
            this.taskId = taskId;
            this.taskTitle = taskTitle == null ? "" : taskTitle;
            this.plannedMinutes = plannedMinutes;
            this.actualSeconds = actualSeconds;
            this.differenceSeconds = differenceSeconds;
        }
    }

    /** Average closed-session duration for tasks sharing a category or project. */
    public static final class SimilarTaskAverage {

        public final long taskId;
        public final long averageSeconds;
        public final int sampleTasks;

        public SimilarTaskAverage(long taskId, long averageSeconds, int sampleTasks) {
            this.taskId = taskId;
            this.averageSeconds = averageSeconds;
            this.sampleTasks = sampleTasks;
        }
    }
}

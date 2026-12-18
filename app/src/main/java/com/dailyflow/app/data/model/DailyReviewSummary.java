package com.dailyflow.app.data.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only counters shown at the top of the optional daily review.
 *
 * <p>These values are snapshots: once copied into {@code daily_reviews}, later task or
 * session edits never rewrite an old review.</p>
 */
public final class DailyReviewSummary {

    public final LocalDate date;
    public final int completedCount;
    public final int inProgressCount;
    public final int pausedCount;
    /** Distinct occurrences that were postponed on this date. */
    public final int postponedCount;
    public final long trackedSeconds;
    public final List<TimeReport.CategoryTime> byCategory;
    public final List<TimeReport.ProjectTime> byProject;

    public DailyReviewSummary(LocalDate date, int completedCount, int inProgressCount,
                              int pausedCount, int postponedCount, long trackedSeconds,
                              List<TimeReport.CategoryTime> byCategory,
                              List<TimeReport.ProjectTime> byProject) {
        this.date = date;
        this.completedCount = completedCount;
        this.inProgressCount = inProgressCount;
        this.pausedCount = pausedCount;
        this.postponedCount = postponedCount;
        this.trackedSeconds = trackedSeconds;
        this.byCategory = byCategory;
        this.byProject = byProject;
    }
}

package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.DailyReviewSummary;
import com.dailyflow.app.data.model.TimeReport;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the read-only counters shown before the three optional daily-review questions.
 *
 * <p>Counters come from the authoritative per-occurrence completion rows and the same
 * session selection used by {@link TimeReportEngine}, so the review can never disagree
 * with the time report for the day.</p>
 */
public final class DailyReviewEngine {

    private DailyReviewEngine() {
    }

    public static DailyReviewSummary build(LocalDate date, List<TaskEntity> tasks,
                                           List<TaskCompletionEntity> completions,
                                           List<TaskTimeSessionEntity> sessions,
                                           List<TaskPostponementEntity> postponements,
                                           List<CategoryEntity> categories,
                                           long nowMillis) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String targetIso = target.toString();
        int completed = 0;
        int inProgress = 0;
        int paused = 0;

        for (TaskCompletionEntity completion : safe(completions)) {
            if (!targetIso.equals(completion.date)) {
                continue;
            }
            if (TaskEntity.STATUS_DONE.equals(completion.status)) {
                completed++;
            } else if (TaskEntity.STATUS_IN_PROGRESS.equals(completion.status)) {
                inProgress++;
            } else if (TaskEntity.STATUS_PAUSED.equals(completion.status)) {
                paused++;
            }
        }

        Set<Long> postponedTasks = new HashSet<>();
        for (TaskPostponementEntity postponement : safe(postponements)) {
            if (targetIso.equals(postponement.occurrenceDate)) {
                postponedTasks.add(postponement.taskId);
            }
        }

        TimeReport report = TimeReportEngine.build(tasks, categories, sessions,
                completions, target, target, nowMillis);

        return new DailyReviewSummary(target, completed, inProgress, paused,
                postponedTasks.size(), report.totalSeconds,
                report.byCategory, report.byProject);
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? Collections.emptyList() : values;
    }
}

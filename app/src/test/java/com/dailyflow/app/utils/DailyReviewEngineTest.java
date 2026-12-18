package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.DailyReviewSummary;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DailyReviewEngineTest {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 20);

    private static long at(int hour, int minute) {
        return LocalDateTime.of(2026, 5, 20, hour, minute)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static TaskEntity task(long id, String title, long categoryId, String project) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.title = title;
        task.categoryId = categoryId;
        task.project = project == null ? "" : project;
        return task;
    }

    private static CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "category", "");
        category.id = id;
        return category;
    }

    private static TaskCompletionEntity completion(long taskId, String status, LocalDate date) {
        return new TaskCompletionEntity(taskId, date.toString(), status, "");
    }

    private static TaskTimeSessionEntity session(long taskId, long start, long end,
                                                 String state) {
        TaskTimeSessionEntity session = new TaskTimeSessionEntity();
        session.taskId = taskId;
        session.occurrenceDate = DAY.toString();
        session.startedAtEpochMillis = start;
        session.endedAtEpochMillis = end;
        session.durationSeconds = Math.max(0L, (end - start) / 1000L);
        session.state = state;
        session.activeSlot = TaskTimeSessionEntity.STATE_RUNNING.equals(state)
                ? TaskTimeSessionEntity.ACTIVE_SLOT : null;
        session.source = TaskTimeSessionEntity.SOURCE_AUTO;
        return session;
    }

    private static TaskPostponementEntity postponement(long taskId, LocalDate date) {
        TaskPostponementEntity postponement = new TaskPostponementEntity();
        postponement.taskId = taskId;
        postponement.occurrenceDate = date.toString();
        postponement.kind = TaskPostponementEntity.KIND_REMINDER;
        postponement.fromAt = "";
        postponement.toAt = "";
        return postponement;
    }

    private static DailyReviewSummary build(LocalDate date, List<TaskEntity> tasks,
                                            List<TaskCompletionEntity> completions,
                                            List<TaskTimeSessionEntity> sessions,
                                            List<TaskPostponementEntity> postponements,
                                            List<CategoryEntity> categories) {
        return DailyReviewEngine.build(date, tasks, completions, sessions,
                postponements, categories, 9_999_999L);
    }

    @Test
    public void countsCompletedInProgressPausedAndDistinctPostponedOccurrences() {
        List<TaskEntity> tasks = Arrays.asList(
                task(1L, "Done", 10L, ""),
                task(2L, "Active", 10L, ""),
                task(3L, "Paused", 10L, ""),
                task(4L, "Todo", 10L, ""));
        List<TaskCompletionEntity> completions = Arrays.asList(
                completion(1L, TaskEntity.STATUS_DONE, DAY),
                completion(2L, TaskEntity.STATUS_IN_PROGRESS, DAY),
                completion(3L, TaskEntity.STATUS_PAUSED, DAY),
                completion(4L, TaskEntity.STATUS_TODO, DAY),
                completion(1L, TaskEntity.STATUS_DONE, DAY.minusDays(1)));
        List<TaskPostponementEntity> postponements = Arrays.asList(
                postponement(2L, DAY),
                postponement(2L, DAY),
                postponement(3L, DAY),
                postponement(3L, DAY.minusDays(1)));

        DailyReviewSummary summary = build(DAY, tasks, completions,
                Collections.emptyList(), postponements,
                Arrays.asList(category(10L, "Work")));

        assertEquals(DAY, summary.date);
        assertEquals(1, summary.completedCount);
        assertEquals(1, summary.inProgressCount);
        assertEquals(1, summary.pausedCount);
        assertEquals(2, summary.postponedCount);
        assertEquals(0L, summary.trackedSeconds);
    }

    @Test
    public void trackedTimeAndDistributionMatchTheDay() {
        List<TaskEntity> tasks = Arrays.asList(
                task(1L, "Draft", 10L, "Alpha"),
                task(2L, "Clean", 20L, ""));
        List<TaskTimeSessionEntity> sessions = Arrays.asList(
                session(1L, at(9, 0), at(9, 10), TaskTimeSessionEntity.STATE_CLOSED),
                session(2L, at(10, 0), at(10, 5), TaskTimeSessionEntity.STATE_CLOSED),
                session(1L, at(11, 0), at(12, 0), TaskTimeSessionEntity.STATE_INTERRUPTED),
                session(2L, at(13, 0), at(13, 5), TaskTimeSessionEntity.STATE_CLOSED));

        DailyReviewSummary summary = build(DAY, tasks, Collections.emptyList(), sessions,
                Collections.emptyList(),
                Arrays.asList(category(10L, "Work"), category(20L, "Home")));

        assertEquals(1_200L, summary.trackedSeconds);
        assertEquals(2, summary.byCategory.size());
        assertEquals("Work", summary.byCategory.get(0).categoryName);
        assertEquals(600L, summary.byCategory.get(0).seconds);
        assertEquals("Home", summary.byCategory.get(1).categoryName);
        assertEquals(600L, summary.byCategory.get(1).seconds);

        assertEquals(2, summary.byProject.size());
        assertEquals("Alpha", summary.byProject.get(0).project);
        assertEquals(600L, summary.byProject.get(0).seconds);
        assertEquals("", summary.byProject.get(1).project);
        assertEquals(600L, summary.byProject.get(1).seconds);
    }

    @Test
    public void reviewSnapshotDoesNotChangeWhenMoreTimeIsAdded() {
        List<TaskEntity> tasks = Collections.singletonList(task(1L, "Draft", 10L, ""));
        List<CategoryEntity> categories = Collections.singletonList(category(10L, "Work"));
        List<TaskTimeSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1L, at(9, 0), at(9, 10), TaskTimeSessionEntity.STATE_CLOSED));

        DailyReviewSummary first = build(DAY, tasks, Collections.emptyList(), sessions,
                Collections.emptyList(), categories);
        assertEquals(600L, first.trackedSeconds);

        sessions.add(session(1L, at(10, 0), at(10, 5),
                TaskTimeSessionEntity.STATE_CLOSED));
        DailyReviewSummary second = build(DAY, tasks, Collections.emptyList(), sessions,
                Collections.emptyList(), categories);

        assertEquals(600L, first.trackedSeconds);
        assertEquals(900L, second.trackedSeconds);
        assertEquals(1, first.byCategory.size());
    }

    @Test
    public void otherDaysAreIgnored() {
        List<TaskEntity> tasks = Collections.singletonList(task(1L, "Draft", 10L, ""));
        List<TaskCompletionEntity> completions = Arrays.asList(
                completion(1L, TaskEntity.STATUS_DONE, DAY),
                completion(1L, TaskEntity.STATUS_DONE, DAY.minusDays(1)));
        List<TaskTimeSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1L, at(9, 0), at(9, 10), TaskTimeSessionEntity.STATE_CLOSED));
        TaskTimeSessionEntity yesterday = session(1L, at(9, 0), at(9, 20),
                TaskTimeSessionEntity.STATE_CLOSED);
        yesterday.occurrenceDate = DAY.minusDays(1).toString();
        sessions.add(yesterday);

        DailyReviewSummary summary = build(DAY, tasks, completions, sessions,
                Collections.emptyList(),
                Collections.singletonList(category(10L, "Work")));

        assertEquals(1, summary.completedCount);
        assertEquals(600L, summary.trackedSeconds);
    }

    @Test
    public void emptyDayProducesZeroCountsAndNoDistribution() {
        DailyReviewSummary summary = build(DAY, Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());

        assertEquals(0, summary.completedCount);
        assertEquals(0, summary.inProgressCount);
        assertEquals(0, summary.pausedCount);
        assertEquals(0, summary.postponedCount);
        assertEquals(0L, summary.trackedSeconds);
        assertEquals(0, summary.byCategory.size());
        assertEquals(0, summary.byProject.size());
    }
}

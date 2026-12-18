package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.TimeReport;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class TimeReportEngineTest {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 20);
    private static final ZoneId UTC = ZoneOffset.UTC;

    private static long at(int hour, int minute, int second) {
        return LocalDateTime.of(2026, 5, 20, hour, minute, second)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static TaskEntity task(long id, String title, long categoryId,
                                   int estimatedMinutes, String project) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.title = title;
        task.categoryId = categoryId;
        task.estimatedMinutes = estimatedMinutes;
        task.project = project == null ? "" : project;
        return task;
    }

    private static CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "category", "");
        category.id = id;
        return category;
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

    private static TaskCompletionEntity completion(long taskId, String status) {
        return new TaskCompletionEntity(taskId, DAY.toString(), status, "");
    }

    private static TimeReport build(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                    List<TaskTimeSessionEntity> sessions,
                                    List<TaskCompletionEntity> completions, long nowMillis,
                                    ZoneId zone) {
        return TimeReportEngine.build(tasks, categories, sessions, completions,
                DAY, DAY, nowMillis, zone);
    }

    private static TimeReport.TaskTime byTask(TimeReport report, long taskId) {
        for (TimeReport.TaskTime row : report.byTask) {
            if (row.taskId == taskId) {
                return row;
            }
        }
        return null;
    }

    private static TimeReport.SimilarTaskAverage average(TimeReport report, long taskId) {
        for (TimeReport.SimilarTaskAverage row : report.similarAverages) {
            if (row.taskId == taskId) {
                return row;
            }
        }
        return null;
    }

    @Test
    public void reportExcludesInterruptedTimeAndComparesEstimate() {
        TaskEntity focus = task(1L, "Focus", 10L, 60, "");
        TaskTimeSessionEntity interrupted = session(1L, at(9, 0, 0), at(10, 0, 0),
                TaskTimeSessionEntity.STATE_INTERRUPTED);
        TaskTimeSessionEntity closed = session(1L, at(10, 0, 0), at(10, 30, 0),
                TaskTimeSessionEntity.STATE_CLOSED);

        TimeReport report = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(interrupted, closed), Collections.emptyList(),
                9_999_999L, UTC);

        assertEquals(1_800L, report.totalSeconds);
        assertEquals(1, report.plannedVsActual.size());
        assertEquals(1_800L, report.plannedVsActual.get(0).actualSeconds);
        assertEquals(60L, report.plannedVsActual.get(0).plannedMinutes);
        assertEquals(-1_800L, report.plannedVsActual.get(0).differenceSeconds);
        assertEquals(1_800L, byTask(report, 1L).seconds);
    }

    @Test
    public void groupsByTaskCategoryAndProject() {
        TaskEntity first = task(1L, "Draft", 10L, 0, "Alpha");
        TaskEntity second = task(2L, "Clean", 20L, 0, "");
        TaskTimeSessionEntity firstSession = session(1L, at(9, 0, 0), at(9, 10, 0),
                TaskTimeSessionEntity.STATE_CLOSED);
        TaskTimeSessionEntity secondSession = session(2L, at(10, 0, 0), at(10, 5, 0),
                TaskTimeSessionEntity.STATE_CLOSED);

        TimeReport report = build(Arrays.asList(first, second),
                Arrays.asList(category(10L, "Work"), category(20L, "Home")),
                Arrays.asList(firstSession, secondSession), Collections.emptyList(),
                9_999_999L, UTC);

        assertEquals(2, report.byTask.size());
        assertEquals(1L, report.byTask.get(0).taskId);
        assertEquals("Draft", report.byTask.get(0).taskTitle);
        assertEquals(600L, report.byTask.get(0).seconds);
        assertEquals(300L, report.byTask.get(1).seconds);

        assertEquals(2, report.byCategory.size());
        assertEquals("Work", report.byCategory.get(0).categoryName);
        assertEquals(600L, report.byCategory.get(0).seconds);
        assertEquals("Home", report.byCategory.get(1).categoryName);
        assertEquals(300L, report.byCategory.get(1).seconds);

        assertEquals(2, report.byProject.size());
        assertEquals("Alpha", report.byProject.get(0).project);
        assertEquals(600L, report.byProject.get(0).seconds);
        assertEquals("", report.byProject.get(1).project);
        assertEquals(300L, report.byProject.get(1).seconds);
    }

    @Test
    public void untrackedTasksHaveCompletionsButNoTrackedTime() {
        TaskEntity done = task(1L, "Done without timer", 10L, 0, "");
        TaskEntity cancelled = task(2L, "Cancelled", 10L, 0, "");
        TaskEntity skipped = task(3L, "Skipped", 10L, 0, "");
        TaskEntity archived = task(4L, "Archived", 10L, 0, "");
        archived.isArchived = true;
        TaskEntity untouched = task(5L, "No completion", 10L, 0, "");

        TimeReport report = build(
                Arrays.asList(done, cancelled, skipped, archived, untouched),
                Arrays.asList(category(10L, "Work")), Collections.emptyList(),
                Arrays.asList(
                        completion(1L, TaskEntity.STATUS_DONE),
                        completion(2L, TaskEntity.STATUS_CANCELLED),
                        completion(3L, TaskEntity.STATUS_SKIPPED),
                        completion(4L, TaskEntity.STATUS_DONE)),
                9_999_999L, UTC);

        assertEquals(0L, report.totalSeconds);
        assertEquals(1, report.untrackedTasks.size());
        assertEquals(1L, report.untrackedTasks.get(0).taskId);
        assertEquals(0L, report.untrackedTasks.get(0).seconds);
    }

    @Test
    public void emptyRangeProducesEmptyReportWithoutDivisionByZero() {
        TimeReport report = build(Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(), 1_000L, UTC);

        assertEquals(0L, report.totalSeconds);
        assertTrue(report.isEmpty());
        assertTrue(report.byTask.isEmpty());
        assertTrue(report.byCategory.isEmpty());
        assertTrue(report.byProject.isEmpty());
        assertTrue(report.plannedVsActual.isEmpty());
        assertTrue(report.similarAverages.isEmpty());
        assertTrue(report.untrackedTasks.isEmpty());
        assertEquals(24, report.hourBuckets.length);
        for (long bucket : report.hourBuckets) {
            assertEquals(0L, bucket);
        }
    }

    @Test
    public void similarTaskAverageUsesOnlyClosedSessions() {
        TaskEntity first = task(1L, "First", 10L, 0, "Alpha");
        TaskEntity second = task(2L, "Second", 10L, 0, "Beta");
        TaskEntity third = task(3L, "Third", 20L, 0, "Alpha");
        long runningStart = at(12, 0, 0);
        long now = runningStart + 120_000L;

        TaskTimeSessionEntity firstClosed = session(1L, at(9, 0, 0), at(9, 6, 40),
                TaskTimeSessionEntity.STATE_CLOSED); // 400s
        TaskTimeSessionEntity secondClosed = session(2L, at(10, 0, 0), at(10, 5, 0),
                TaskTimeSessionEntity.STATE_CLOSED); // 300s
        TaskTimeSessionEntity secondRunning = session(2L, runningStart, 0L,
                TaskTimeSessionEntity.STATE_RUNNING); // 120s live, excluded from average
        TaskTimeSessionEntity thirdClosed = session(3L, at(11, 0, 0), at(11, 15, 0),
                TaskTimeSessionEntity.STATE_CLOSED); // 900s

        TimeReport report = build(Arrays.asList(first, second, third),
                Arrays.asList(category(10L, "Work"), category(20L, "Home")),
                Arrays.asList(firstClosed, secondClosed, secondRunning, thirdClosed),
                Collections.emptyList(), now, UTC);

        // First and Second share a category; First and Third share a project.
        TimeReport.SimilarTaskAverage firstAverage = average(report, 1L);
        assertNotNull(firstAverage);
        assertEquals(600L, firstAverage.averageSeconds);
        assertEquals(2, firstAverage.sampleTasks);

        assertEquals(400L, average(report, 2L).averageSeconds);
        assertEquals(400L, average(report, 3L).averageSeconds);
        assertEquals(1_720L, report.totalSeconds);
    }

    @Test
    public void manualAndAutomaticTimeAreReportedSeparately() {
        TaskEntity focus = task(1L, "Focus", 10L, 0, "");
        TaskTimeSessionEntity automatic = session(1L, at(10, 0, 0), at(10, 10, 0),
                TaskTimeSessionEntity.STATE_CLOSED); // 600s AUTO
        TaskTimeSessionEntity manual = session(1L, at(11, 0, 0), at(11, 5, 0),
                TaskTimeSessionEntity.STATE_CLOSED); // 300s MANUAL
        manual.source = TaskTimeSessionEntity.SOURCE_MANUAL;
        long runningStart = at(12, 0, 0);
        TaskTimeSessionEntity running = session(1L, runningStart, 0L,
                TaskTimeSessionEntity.STATE_RUNNING);

        TimeReport report = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(automatic, manual, running), Collections.emptyList(),
                runningStart + 120_000L, UTC);

        assertEquals(1_020L, report.totalSeconds);
        assertEquals(720L, report.automaticSeconds);
        assertEquals(300L, report.manualSeconds);
    }

    @Test
    public void recordedOccurrenceDateIsTimeZoneIndependent() {
        TaskEntity focus = task(1L, "Focus", 10L, 0, "");
        TaskTimeSessionEntity closed = session(1L, at(10, 0, 0), at(10, 10, 0),
                TaskTimeSessionEntity.STATE_CLOSED);

        TimeReport utc = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(closed), Collections.emptyList(), 9_999_999L, UTC);
        TimeReport riyadh = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(closed), Collections.emptyList(), 9_999_999L,
                ZoneId.of("Asia/Riyadh"));

        assertEquals(600L, utc.totalSeconds);
        assertEquals(600L, riyadh.totalSeconds);
    }

    @Test
    public void blankOccurrenceDateFallsBackToTheSessionStartDate() {
        TaskEntity focus = task(1L, "Focus", 10L, 0, "");
        TaskTimeSessionEntity legacy = session(1L,
                LocalDateTime.of(2026, 5, 20, 23, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
                LocalDateTime.of(2026, 5, 20, 23, 40).toInstant(ZoneOffset.UTC).toEpochMilli(),
                TaskTimeSessionEntity.STATE_CLOSED);
        legacy.occurrenceDate = "";

        TimeReport utc = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(legacy), Collections.emptyList(), 9_999_999L, UTC);
        TimeReport riyadh = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(legacy), Collections.emptyList(), 9_999_999L,
                ZoneId.of("Asia/Riyadh"));

        // 23:30 UTC is still 20 May in UTC, but already 21 May in Riyadh.
        assertEquals(600L, utc.totalSeconds);
        assertEquals(0L, riyadh.totalSeconds);
    }

    @Test
    public void clockChangeWithEarlierEndClampsToZeroAndKeepsOriginalRow() {
        TaskEntity focus = task(1L, "Focus", 10L, 0, "");
        TaskTimeSessionEntity broken = session(1L, at(10, 0, 0), at(9, 0, 0),
                TaskTimeSessionEntity.STATE_CLOSED);
        broken.durationSeconds = 0L;

        TimeReport report = build(Arrays.asList(focus), Arrays.asList(category(10L, "Work")),
                Arrays.asList(broken), Arrays.asList(completion(1L, TaskEntity.STATUS_DONE)),
                9_999_999L, UTC);

        assertEquals(0L, report.totalSeconds);
        assertEquals(at(10, 0, 0), broken.startedAtEpochMillis);
        assertEquals(at(9, 0, 0), broken.endedAtEpochMillis);
        assertEquals(1, report.untrackedTasks.size());
        assertNull(byTask(report, 1L));
    }
}

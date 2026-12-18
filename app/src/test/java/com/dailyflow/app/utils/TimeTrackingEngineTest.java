package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TimeTrackingEngineTest {

    private static TaskTimeSessionEntity session(long start, long end, String state) {
        return session(start, end, state, TaskTimeSessionEntity.SOURCE_AUTO);
    }

    private static TaskTimeSessionEntity session(long start, long end, String state,
                                                 String source) {
        TaskTimeSessionEntity session = new TaskTimeSessionEntity();
        session.taskId = 1L;
        session.startedAtEpochMillis = start;
        session.endedAtEpochMillis = end;
        session.durationSeconds = Math.max(0L, (end - start) / 1000L);
        session.state = state;
        session.activeSlot = TaskTimeSessionEntity.STATE_RUNNING.equals(state) ? 1 : null;
        session.source = source;
        return session;
    }

    @Test
    public void closedSessionUsesRecordedDuration() {
        TaskTimeSessionEntity closed = session(1_000L, 61_000L,
                TaskTimeSessionEntity.STATE_CLOSED);
        assertEquals(60L, TimeTrackingEngine.sessionSeconds(closed, 10_000_000L));
        assertTrue(TimeTrackingEngine.countsTowardTotals(closed));
    }

    @Test
    public void runningSessionUsesElapsedTimeAndIsClamped() {
        TaskTimeSessionEntity running = session(1_000L, 0L,
                TaskTimeSessionEntity.STATE_RUNNING);
        assertEquals(90L, TimeTrackingEngine.sessionSeconds(running, 91_000L));
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(running, 1_000L));
        assertTrue(TimeTrackingEngine.countsTowardTotals(running));
    }

    @Test
    public void interruptedAndCorrectedSessionsContributeZero() {
        TaskTimeSessionEntity interrupted = session(1_000L, 2_000L,
                TaskTimeSessionEntity.STATE_INTERRUPTED);
        TaskTimeSessionEntity corrected = session(1_000L, 2_000L,
                TaskTimeSessionEntity.STATE_CORRECTED);
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(interrupted, 10_000L));
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(corrected, 10_000L));
        assertFalse(TimeTrackingEngine.countsTowardTotals(interrupted));
        assertFalse(TimeTrackingEngine.countsTowardTotals(corrected));
    }

    @Test
    public void negativeDurationClampsToZero() {
        assertEquals(0L, TimeTrackingEngine.durationSeconds(2_000L, 1_000L));
        assertEquals(0L, TimeTrackingEngine.activeElapsedSeconds(2_000L, 1_000L));
    }

    @Test
    public void totalSkipsInterruptedHistory() {
        List<TaskTimeSessionEntity> sessions = Arrays.asList(
                session(0L, 60_000L, TaskTimeSessionEntity.STATE_CLOSED),
                session(0L, 120_000L, TaskTimeSessionEntity.STATE_INTERRUPTED),
                session(0L, 30_000L, TaskTimeSessionEntity.STATE_CLOSED));
        assertEquals(90L, TimeTrackingEngine.totalSeconds(sessions, 1_000_000L));
    }

    @Test
    public void groupsSecondsByTaskCategoryAndProject() {
        TaskTimeSessionEntity first = session(0L, 60_000L,
                TaskTimeSessionEntity.STATE_CLOSED);
        TaskTimeSessionEntity second = session(0L, 30_000L,
                TaskTimeSessionEntity.STATE_CLOSED);
        second.taskId = 2L;

        Map<Long, Long> categoryByTask = new HashMap<>();
        categoryByTask.put(1L, 10L);
        categoryByTask.put(2L, 20L);
        Map<Long, String> projectByTask = new HashMap<>();
        projectByTask.put(1L, "Alpha");
        projectByTask.put(2L, "");

        Map<Long, Long> byTask = TimeTrackingEngine.secondsByTask(
                Arrays.asList(first, second), 1_000_000L);
        assertEquals(60L, (long) byTask.get(1L));
        assertEquals(30L, (long) byTask.get(2L));

        Map<Long, Long> byCategory = TimeTrackingEngine.secondsByCategory(
                Arrays.asList(first, second), categoryByTask, 1_000_000L);
        assertEquals(60L, (long) byCategory.get(10L));
        assertEquals(30L, (long) byCategory.get(20L));

        Map<String, Long> byProject = TimeTrackingEngine.secondsByProject(
                Arrays.asList(first, second), projectByTask, 1_000_000L);
        assertEquals(60L, (long) byProject.get("Alpha"));
        assertEquals(30L, (long) byProject.get(""));
    }

    @Test
    public void hourBucketsSplitSessionsAcrossHourAndMidnight() {
        // 2026-05-20 23:30:00 UTC -> 2026-05-21 00:30:00 UTC
        long start = LocalDateTime.of(2026, 5, 20, 23, 30)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
        long end = LocalDateTime.of(2026, 5, 21, 0, 30)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
        long[] buckets = TimeTrackingEngine.hourBuckets(
                Arrays.asList(session(start, end, TaskTimeSessionEntity.STATE_CLOSED)),
                end, ZoneOffset.UTC);

        assertEquals(24, buckets.length);
        assertEquals(1_800L, buckets[23]);
        assertEquals(1_800L, buckets[0]);
        long other = 0L;
        for (int i = 1; i < 23; i++) {
            other += buckets[i];
        }
        assertEquals(0L, other);
    }

    @Test
    public void interruptedSessionsNeverReachHourBuckets() {
        long start = LocalDateTime.of(2026, 5, 20, 10, 0)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
        long end = LocalDateTime.of(2026, 5, 20, 11, 0)
                .toInstant(ZoneOffset.UTC).toEpochMilli();
        long[] buckets = TimeTrackingEngine.hourBuckets(
                Arrays.asList(session(start, end, TaskTimeSessionEntity.STATE_INTERRUPTED)),
                end, ZoneOffset.UTC);
        for (long bucket : buckets) {
            assertEquals(0L, bucket);
        }
    }

    @Test
    public void formatsDurationsForPeople() {
        assertEquals("0m", TimeTrackingEngine.formatDuration(0L));
        assertEquals("0m", TimeTrackingEngine.formatDuration(59L));
        assertEquals("1m", TimeTrackingEngine.formatDuration(60L));
        assertEquals("59m", TimeTrackingEngine.formatDuration(3_599L));
        assertEquals("1h", TimeTrackingEngine.formatDuration(3_600L));
        assertEquals("1h 05m", TimeTrackingEngine.formatDuration(3_900L));
        assertEquals("2h", TimeTrackingEngine.formatDuration(7_200L));
    }
}

package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;

import com.dailyflow.app.data.entity.TaskEntity;

import org.junit.Test;

import java.time.LocalDate;

/**
 * Proves the editor uses the occurrence a caller opened rather than silently
 * falling back to today, while still supporting generic entry points.
 */
public class OccurrenceDatesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
    private static final LocalDate HISTORICAL = LocalDate.of(2026, 5, 20);

    private static TaskEntity task(String type, LocalDate start) {
        TaskEntity task = new TaskEntity();
        task.taskType = type;
        task.startDate = start.toString();
        return task;
    }

    @Test
    public void historicalOccurrenceWinsForRecurringTask() {
        TaskEntity recurring = task(TaskEntity.TYPE_RECURRING, TODAY.minusMonths(3));

        assertEquals(HISTORICAL,
                OccurrenceDates.forEditor(HISTORICAL, recurring, TODAY));
    }

    @Test
    public void historicalOccurrenceWinsForOneTimeTask() {
        TaskEntity oneTime = task(TaskEntity.TYPE_ONE_TIME, TODAY);

        assertEquals(HISTORICAL,
                OccurrenceDates.forEditor(HISTORICAL, oneTime, TODAY));
    }

    @Test
    public void recurringTaskWithoutOccurrenceFallsBackToToday() {
        TaskEntity recurring = task(TaskEntity.TYPE_RECURRING, TODAY.minusMonths(3));

        assertEquals(TODAY, OccurrenceDates.forEditor(null, recurring, TODAY));
    }

    @Test
    public void oneTimeTaskWithoutOccurrenceFallsBackToStartDate() {
        TaskEntity oneTime = task(TaskEntity.TYPE_ONE_TIME, TODAY.minusDays(4));

        assertEquals(TODAY.minusDays(4),
                OccurrenceDates.forEditor(null, oneTime, TODAY));
    }

    @Test
    public void nullRequestedDateAndNullTaskFallsBackToToday() {
        assertEquals(TODAY, OccurrenceDates.forEditor(null, null, TODAY));
    }
}

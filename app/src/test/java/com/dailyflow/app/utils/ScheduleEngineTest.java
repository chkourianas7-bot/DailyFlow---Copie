package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.TaskEntity;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;

public class ScheduleEngineTest {

    private static TaskEntity task(String type, String rule, String start, String due) {
        TaskEntity task = new TaskEntity();
        task.id = 1;
        task.taskType = type;
        task.repeatRule = rule;
        task.startDate = start;
        task.dueDate = due;
        return task;
    }

    @Test
    public void oneTimeTaskIsScheduledOnlyOnStartDate() {
        TaskEntity task = task(TaskEntity.TYPE_ONE_TIME, "NONE", "2026-05-04", null);

        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 4)));
        assertFalse(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 5)));
        assertFalse(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 3)));
    }

    @Test
    public void dailyRecurrenceRespectsStartAndDueDates() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-04", "2026-05-06");

        assertFalse(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 3)));
        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 4)));
        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 5)));
        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 6)));
        assertFalse(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 7)));
    }

    @Test
    public void weekdaysAndWeekendsUseTheRightDays() {
        TaskEntity weekdays = task(TaskEntity.TYPE_RECURRING, "WEEKDAYS",
                "2026-05-04", null);
        TaskEntity weekends = task(TaskEntity.TYPE_RECURRING, "WEEKENDS",
                "2026-05-04", null);

        assertTrue(ScheduleEngine.isScheduledOn(weekdays, LocalDate.of(2026, 5, 8)));
        assertFalse(ScheduleEngine.isScheduledOn(weekdays, LocalDate.of(2026, 5, 9)));
        assertTrue(ScheduleEngine.isScheduledOn(weekends, LocalDate.of(2026, 5, 9)));
        assertFalse(ScheduleEngine.isScheduledOn(weekends, LocalDate.of(2026, 5, 8)));
    }

    @Test
    public void specificDaysAreParsedAndNormalized() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING,
                "DAYS:MONDAY,WEDNESDAY", "2026-05-04", null);

        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 4)));
        assertFalse(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 5)));
        assertTrue(ScheduleEngine.isScheduledOn(task, LocalDate.of(2026, 5, 6)));

        EnumSet<DayOfWeek> days = EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY);
        assertEquals("DAYS:MONDAY,FRIDAY", ScheduleEngine.specificDaysRule(days));
    }

    @Test
    public void invalidRulesFallBackToNone() {
        assertEquals(ScheduleEngine.RULE_NONE, ScheduleEngine.normalizeRule(null));
        assertEquals(ScheduleEngine.RULE_NONE, ScheduleEngine.normalizeRule("SOMETIMES"));
        assertEquals(ScheduleEngine.RULE_NONE,
                ScheduleEngine.normalizeRule("DAYS:NOTADAY"));
        assertEquals(ScheduleEngine.RULE_WEEKLY,
                ScheduleEngine.normalizeRule(" weekly "));
    }

    @Test
    public void latestScheduledDateLooksBackwardsOnly() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null);

        assertEquals(LocalDate.of(2026, 5, 9),
                ScheduleEngine.latestScheduledDateBefore(task,
                        LocalDate.of(2026, 5, 10), 7));
        assertNull(ScheduleEngine.latestScheduledDateBefore(task,
                LocalDate.of(2026, 5, 10), 0));
    }

    @Test
    public void recurringTaskRequiresBothTypeAndRule() {
        TaskEntity recurring = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null);
        TaskEntity missingRule = task(TaskEntity.TYPE_RECURRING, "NONE",
                "2026-05-01", null);
        TaskEntity oneTime = task(TaskEntity.TYPE_ONE_TIME, "DAILY",
                "2026-05-01", null);

        assertTrue(ScheduleEngine.isRecurring(recurring));
        assertFalse(ScheduleEngine.isRecurring(missingRule));
        assertFalse(ScheduleEngine.isRecurring(oneTime));
    }
}

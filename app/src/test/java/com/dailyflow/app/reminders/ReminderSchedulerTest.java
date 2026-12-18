package com.dailyflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.dailyflow.app.data.entity.TaskEntity;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class ReminderSchedulerTest {

    private static TaskEntity task(String type, String rule, String start, String due,
                                   String time) {
        TaskEntity task = new TaskEntity();
        task.id = 1;
        task.taskType = type;
        task.repeatRule = rule;
        task.startDate = start;
        task.dueDate = due;
        task.reminderEnabled = true;
        task.reminderTime = time;
        return task;
    }

    @Test
    public void oneTimeReminderUsesStartDateAndTime() {
        TaskEntity task = task(TaskEntity.TYPE_ONE_TIME, "NONE",
                "2026-05-20", null, "09:00");

        LocalDateTime trigger = ReminderScheduler.nextTrigger(task,
                LocalDateTime.of(2026, 5, 20, 8, 0));
        assertEquals(LocalDateTime.of(2026, 5, 20, 9, 0), trigger);

        assertNull(ReminderScheduler.nextTrigger(task,
                LocalDateTime.of(2026, 5, 20, 10, 0)));
        assertEquals(LocalDateTime.of(2026, 5, 20, 9, 0),
                ReminderScheduler.nextTrigger(task,
                        LocalDateTime.of(2026, 5, 19, 10, 0)));
    }

    @Test
    public void dailyReminderRollsToTheNextDayWhenTimePassed() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null, "09:00");

        assertEquals(LocalDateTime.of(2026, 5, 21, 9, 0),
                ReminderScheduler.nextTrigger(task,
                        LocalDateTime.of(2026, 5, 20, 10, 0)));
    }

    @Test
    public void weeklyReminderFindsTheNextMatchingWeekday() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING, "WEEKLY",
                "2026-05-18", null, "09:00");

        assertEquals(LocalDateTime.of(2026, 5, 25, 9, 0),
                ReminderScheduler.nextTrigger(task,
                        LocalDateTime.of(2026, 5, 20, 10, 0)));
    }

    @Test
    public void dueDateStopsRecurringReminders() {
        TaskEntity task = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-18", "2026-05-20", "09:00");

        assertNull(ReminderScheduler.nextTrigger(task,
                LocalDateTime.of(2026, 5, 20, 10, 0)));
    }

    @Test
    public void disabledArchivedOrMalformedTasksAreNotScheduled() {
        TaskEntity disabled = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null, "09:00");
        disabled.reminderEnabled = false;
        assertNull(ReminderScheduler.nextTrigger(disabled,
                LocalDateTime.of(2026, 5, 20, 8, 0)));

        TaskEntity archived = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null, "09:00");
        archived.isArchived = true;
        assertNull(ReminderScheduler.nextTrigger(archived,
                LocalDateTime.of(2026, 5, 20, 8, 0)));

        TaskEntity malformed = task(TaskEntity.TYPE_RECURRING, "DAILY",
                "2026-05-01", null, "not-a-time");
        assertNull(ReminderScheduler.nextTrigger(malformed,
                LocalDateTime.of(2026, 5, 20, 8, 0)));

        assertNull(ReminderScheduler.nextTrigger(null, LocalDateTime.now()));
    }
}

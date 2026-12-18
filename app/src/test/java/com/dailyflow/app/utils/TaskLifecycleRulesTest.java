package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.TaskEntity;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public class TaskLifecycleRulesTest {

    private static final LocalDate OCCURRENCE = LocalDate.of(2026, 5, 20);
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 21);

    private static TaskEntity oneTime(String start, String due) {
        TaskEntity task = new TaskEntity();
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = "NONE";
        task.startDate = start;
        task.dueDate = due;
        task.title = "Task";
        return task;
    }

    private static TaskEntity daily(String start) {
        TaskEntity task = new TaskEntity();
        task.taskType = TaskEntity.TYPE_RECURRING;
        task.repeatRule = "DAILY";
        task.startDate = start;
        task.title = "Daily";
        return task;
    }

    @Test
    public void todoAllowsStartCompleteCancelAndSkip() {
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_START));
        assertEquals(TaskEntity.STATUS_DONE, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_COMPLETE));
        assertEquals(TaskEntity.STATUS_CANCELLED, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_CANCEL));
        assertEquals(TaskEntity.STATUS_SKIPPED, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_SKIP));
    }

    @Test
    public void inProgressAllowsPauseCompleteCancelAndSkip() {
        assertEquals(TaskEntity.STATUS_PAUSED, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_PAUSE));
        assertEquals(TaskEntity.STATUS_DONE, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_COMPLETE));
        assertEquals(TaskEntity.STATUS_CANCELLED, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_CANCEL));
        // Skip today must keep working on an actively tracked occurrence.
        assertEquals(TaskEntity.STATUS_SKIPPED, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_SKIP));
    }

    @Test
    public void pausedCanResumeAndCompleteButNotStart() {
        assertTrue(TaskLifecycleRules.canTransition(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_RESUME));
        assertTrue(TaskLifecycleRules.canTransition(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_COMPLETE));
        assertTrue(TaskLifecycleRules.canTransition(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_CANCEL));
        assertFalse(TaskLifecycleRules.canTransition(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_START));
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_RESUME));
    }

    @Test
    public void terminalStatusesOnlyReopenToTodo() {
        List<String> terminal = Arrays.asList(
                TaskEntity.STATUS_DONE,
                TaskEntity.STATUS_CANCELLED,
                TaskEntity.STATUS_SKIPPED);
        for (String status : terminal) {
            assertTrue(TaskLifecycleRules.isTerminal(status));
            assertEquals(TaskEntity.STATUS_TODO, TaskLifecycleRules.statusAfter(
                    status, TaskLifecycleRules.ACTION_REOPEN));
            assertTrue(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_REOPEN));
            assertFalse(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_START));
            assertFalse(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_PAUSE));
            assertFalse(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_COMPLETE));
            assertFalse(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_CANCEL));
            assertFalse(TaskLifecycleRules.canTransition(
                    status, TaskLifecycleRules.ACTION_SKIP));
        }
    }

    @Test
    public void invalidTransitionsAreBlocked() {
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_PAUSE));
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, TaskLifecycleRules.ACTION_RESUME));
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_START));
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.ACTION_RESUME));
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_PAUSE));
        assertNull(TaskLifecycleRules.statusAfter(
                TaskEntity.STATUS_TODO, "BOGUS"));
        assertNull(TaskLifecycleRules.statusAfter(
                "BOGUS", TaskLifecycleRules.ACTION_START));
    }

    @Test
    public void actionsForMatchesEachStatus() {
        assertEquals(Arrays.asList(
                        TaskLifecycleRules.ACTION_START,
                        TaskLifecycleRules.ACTION_COMPLETE,
                        TaskLifecycleRules.ACTION_CANCEL,
                        TaskLifecycleRules.ACTION_SKIP),
                TaskLifecycleRules.actionsFor(TaskEntity.STATUS_TODO));
        assertEquals(Arrays.asList(
                        TaskLifecycleRules.ACTION_PAUSE,
                        TaskLifecycleRules.ACTION_COMPLETE,
                        TaskLifecycleRules.ACTION_CANCEL),
                TaskLifecycleRules.actionsFor(TaskEntity.STATUS_IN_PROGRESS));
        assertEquals(Arrays.asList(
                        TaskLifecycleRules.ACTION_RESUME,
                        TaskLifecycleRules.ACTION_COMPLETE,
                        TaskLifecycleRules.ACTION_CANCEL),
                TaskLifecycleRules.actionsFor(TaskEntity.STATUS_PAUSED));
        for (String status : Arrays.asList(
                TaskEntity.STATUS_DONE,
                TaskEntity.STATUS_CANCELLED,
                TaskEntity.STATUS_SKIPPED)) {
            assertEquals(Arrays.asList(TaskLifecycleRules.ACTION_REOPEN),
                    TaskLifecycleRules.actionsFor(status));
        }
        assertTrue(TaskLifecycleRules.actionsFor("BOGUS").isEmpty());
    }

    @Test
    public void nullStatusBehavesAsTodoButUnknownStatusIsRejected() {
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, TaskLifecycleRules.statusAfter(
                null, TaskLifecycleRules.ACTION_START));
        assertEquals(TaskLifecycleRules.actionsFor(TaskEntity.STATUS_TODO),
                TaskLifecycleRules.actionsFor(null));
        assertTrue(TaskLifecycleRules.actionsFor("INVALID").isEmpty());
        assertFalse(TaskLifecycleRules.isTerminal("INVALID"));
    }

    @Test
    public void overdueRequiresPastScheduledOpenOccurrence() {
        TaskEntity task = oneTime("2026-05-20", null);
        assertTrue(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, OCCURRENCE, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, OCCURRENCE, OCCURRENCE));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, TODAY, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                null, TaskEntity.STATUS_TODO, OCCURRENCE, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, null, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, OCCURRENCE, null));
    }

    @Test
    public void doneCancelledAndSkippedAreNotOverdue() {
        TaskEntity task = oneTime("2026-05-20", null);
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_DONE, OCCURRENCE, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_CANCELLED, OCCURRENCE, TODAY));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_SKIPPED, OCCURRENCE, TODAY));
    }

    @Test
    public void pausedTaskCanStillBeOverdueForAnEarlierOccurrence() {
        TaskEntity task = daily("2026-05-01");
        assertTrue(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_PAUSED, LocalDate.of(2026, 5, 19),
                LocalDate.of(2026, 5, 21)));
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_PAUSED, LocalDate.of(2026, 5, 20),
                LocalDate.of(2026, 5, 20)));
    }

    @Test
    public void unscheduledPastDateIsNotOverdue() {
        TaskEntity task = oneTime("2026-05-25", null);
        assertFalse(TaskLifecycleRules.isOverdue(
                task, TaskEntity.STATUS_TODO, OCCURRENCE, TODAY));

        TaskEntity ended = daily("2026-05-01");
        ended.dueDate = "2026-05-10";
        assertFalse(TaskLifecycleRules.isOverdue(
                ended, TaskEntity.STATUS_TODO, LocalDate.of(2026, 5, 15), TODAY));
    }
}

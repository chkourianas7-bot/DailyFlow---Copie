package com.dailyflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.ActiveTimer;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.OverdueReviewCandidate;
import com.dailyflow.app.utils.TimeTrackingEngine;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
public class TaskLifecycleRepositoryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final int BOOT_COUNT = 7;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private long categoryId;
    private TaskEntity task;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repository = new TaskLifecycleRepository(context, db, () -> BOOT_COUNT);
        categoryId = db.categoryDao().insert(
                new CategoryEntity("Home", "#258B55", "home", "2026-05-01T08:00:00"));
        task = insertTask("Task", TaskEntity.TYPE_ONE_TIME, categoryId, DATE);
    }

    @After
    public void tearDown() {
        db.close();
    }

    private TaskEntity insertTask(String title, String type, long category, LocalDate start) {
        TaskEntity entity = new TaskEntity();
        entity.categoryId = category;
        entity.title = title;
        entity.taskType = type;
        entity.repeatRule = TaskEntity.TYPE_RECURRING.equals(type) ? "DAILY" : "NONE";
        entity.startDate = start.toString();
        entity.status = TaskEntity.STATUS_TODO;
        entity.createdAt = "2026-05-01T08:00:00";
        entity.id = db.taskDao().insert(entity);
        return entity;
    }

    private TaskCompletionEntity completion(long taskId, LocalDate date) {
        return db.completionDao().getForDateSync(taskId, date.toString());
    }

    private List<TaskActivityEventEntity> events(long taskId) {
        return db.taskActivityEventDao().getForTaskSync(taskId);
    }

    private int countEvents(long taskId, String type) {
        int count = 0;
        for (TaskActivityEventEntity event : events(taskId)) {
            if (type.equals(event.type)) {
                count++;
            }
        }
        return count;
    }

    @Test
    public void startPauseResumeCompleteKeepsOneSessionAtATime() {
        LifecycleResult start = repository.startTaskSync(task.id, DATE, false);
        assertTrue(start.isSuccess());
        assertEquals(1, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertNotNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskEntity.STATUS_IN_PROGRESS,
                completion(task.id, DATE).status);

        LifecycleResult pause = repository.pauseTaskSync(task.id, DATE, "BREAK", "");
        assertTrue(pause.isSuccess());
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskEntity.STATUS_PAUSED, completion(task.id, DATE).status);
        assertFalse(completion(task.id, DATE).pausedAt.isEmpty());

        LifecycleResult resume = repository.resumeTaskSync(task.id, DATE);
        assertTrue(resume.isSuccess());
        assertEquals(Integer.valueOf(1),
                db.taskTimeSessionDao().getActiveSync().activeSlot);

        LifecycleResult complete = repository.completeTaskSync(task.id, DATE, "");
        assertTrue(complete.isSuccess());
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskEntity.STATUS_DONE, completion(task.id, DATE).status);
        assertFalse(completion(task.id, DATE).completedAt.isEmpty());
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        for (TaskTimeSessionEntity session : db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString())) {
            assertEquals(TaskTimeSessionEntity.STATE_CLOSED, session.state);
            assertNull(session.activeSlot);
        }
    }

    @Test
    public void duplicateStartDoesNotCreateSessionOrEvent() {
        assertTrue(repository.startTaskSync(task.id, DATE, false).isSuccess());
        TaskTimeSessionEntity active = db.taskTimeSessionDao().getActiveSync();
        int eventCount = events(task.id).size();

        assertTrue(repository.startTaskSync(task.id, DATE, false).isSuccess());

        assertEquals(1, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertEquals(active.id, db.taskTimeSessionDao().getActiveSync().id);
        assertEquals(eventCount, events(task.id).size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_STARTED));
    }

    @Test
    public void duplicateCompleteClosesOnceAndDoesNotDuplicateHistory() {
        repository.startTaskSync(task.id, DATE, false);
        assertTrue(repository.completeTaskSync(task.id, DATE, "first").isSuccess());
        TaskCompletionEntity first = completion(task.id, DATE);
        int eventCount = events(task.id).size();

        assertTrue(repository.completeTaskSync(task.id, DATE, "second").isSuccess());

        assertEquals(first.completedAt, completion(task.id, DATE).completedAt);
        assertEquals(1, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_COMPLETED));
        assertEquals(eventCount, events(task.id).size());
    }

    @Test
    public void actionsUseProvidedOverdueOccurrenceDateNotToday() {
        TaskEntity daily = insertTask("Daily past", TaskEntity.TYPE_RECURRING, categoryId,
                DATE.minusDays(10));

        assertTrue(repository.startTaskSync(daily.id, DATE, false).isSuccess());

        TaskTimeSessionEntity active = db.taskTimeSessionDao()
                .getActiveForTaskSync(daily.id, DATE.toString());
        assertNotNull(active);
        assertEquals(DATE.toString(), active.occurrenceDate);
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, completion(daily.id, DATE).status);

        assertTrue(repository.completeTaskSync(daily.id, DATE, "").isSuccess());

        assertEquals(TaskEntity.STATUS_DONE, completion(daily.id, DATE).status);
        assertNull(db.taskTimeSessionDao().getActiveSync());
        for (TaskTimeSessionEntity session : db.taskTimeSessionDao()
                .getForOccurrenceSync(daily.id, DATE.toString())) {
            assertEquals(DATE.toString(), session.occurrenceDate);
        }
    }

    @Test
    public void startingAnotherTaskWithoutPauseReturnsConflictAndWritesNothing() {
        TaskEntity other = insertTask("Other", TaskEntity.TYPE_ONE_TIME, categoryId, DATE);
        assertTrue(repository.startTaskSync(task.id, DATE, false).isSuccess());

        LifecycleResult result = repository.startTaskSync(other.id, DATE, false);

        assertEquals(LifecycleResult.OUTCOME_CONFLICT, result.outcome);
        assertEquals(task.id, result.activeTaskId);
        assertEquals(task.title, result.activeTaskTitle);
        assertNull(completion(other.id, DATE));
        assertEquals(0, db.taskTimeSessionDao()
                .getForOccurrenceSync(other.id, DATE.toString()).size());
        assertEquals(0, events(other.id).size());
    }

    @Test
    public void startingAnotherTaskWithPausePausesPreviousInSameTransaction() {
        TaskEntity other = insertTask("Other", TaskEntity.TYPE_ONE_TIME, categoryId, DATE);
        assertTrue(repository.startTaskSync(task.id, DATE, false).isSuccess());

        LifecycleResult result = repository.startTaskSync(other.id, DATE, true);

        assertTrue(result.isSuccess());
        assertEquals(TaskEntity.STATUS_PAUSED, completion(task.id, DATE).status);
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, completion(other.id, DATE).status);
        assertNull(db.taskTimeSessionDao().getActiveForTaskSync(task.id, DATE.toString()));
        assertNotNull(db.taskTimeSessionDao().getActiveForTaskSync(other.id, DATE.toString()));
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_PAUSED));
        assertEquals("SWITCHING", events(task.id).get(0).reasonCode);
    }

    @Test
    public void concurrentStartsLeaveExactlyOneActiveSession() throws Exception {
        TaskEntity a = insertTask("A", TaskEntity.TYPE_ONE_TIME, categoryId, DATE);
        TaskEntity b = insertTask("B", TaskEntity.TYPE_ONE_TIME, categoryId, DATE);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<LifecycleResult> results = new java.util.concurrent.CopyOnWriteArrayList<>();

        Runnable startA = () -> {
            ready.countDown();
            try {
                go.await();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            results.add(repository.startTaskSync(a.id, DATE, false));
        };
        Runnable startB = () -> {
            ready.countDown();
            try {
                go.await();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            results.add(repository.startTaskSync(b.id, DATE, false));
        };
        pool.execute(startA);
        pool.execute(startB);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(15, TimeUnit.SECONDS));

        int successes = 0;
        for (LifecycleResult result : results) {
            if (result.isSuccess()) {
                successes++;
            }
        }
        assertEquals(2, results.size());
        assertEquals(1, successes);
        assertEquals(1, db.taskTimeSessionDao().getRunningSync().size());
        assertEquals(1, db.taskTimeSessionDao().countSync());
        int startedEvents = countEvents(a.id, TaskActivityEventEntity.TYPE_STARTED)
                + countEvents(b.id, TaskActivityEventEntity.TYPE_STARTED);
        assertEquals(1, startedEvents);
        int completions = (completion(a.id, DATE) == null ? 0 : 1)
                + (completion(b.id, DATE) == null ? 0 : 1);
        assertEquals(1, completions);
    }

    @Test
    public void reopenPreservesSessionsAndPerOccurrenceNextAction() {
        repository.startTaskSync(task.id, DATE, false);
        assertTrue(repository.setNextActionSync(task.id, DATE, "Write intro").isSuccess());
        repository.pauseTaskSync(task.id, DATE, "", "");
        repository.completeTaskSync(task.id, DATE, "Finished draft");
        int sessionCount = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size();

        LifecycleResult reopen = repository.reopenTaskSync(task.id, DATE);

        assertTrue(reopen.isSuccess());
        TaskCompletionEntity reopened = completion(task.id, DATE);
        assertEquals(TaskEntity.STATUS_TODO, reopened.status);
        assertEquals("", reopened.completedAt);
        assertFalse(reopened.reopenedAt.isEmpty());
        assertEquals("Write intro", reopened.nextAction);
        assertEquals(sessionCount, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertEquals(TaskEntity.STATUS_TODO, db.taskDao().getByIdSync(task.id).status);
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_REOPENED));
    }

    @Test
    public void reopeningAgainIsIdempotentAndDoesNotRewriteHistory() {
        repository.startTaskSync(task.id, DATE, false);
        repository.completeTaskSync(task.id, DATE, "");
        repository.reopenTaskSync(task.id, DATE);
        int eventCount = events(task.id).size();

        LifecycleResult second = repository.reopenTaskSync(task.id, DATE);

        assertTrue(second.isSuccess());
        assertEquals(eventCount, events(task.id).size());
        assertEquals(TaskEntity.STATUS_TODO, completion(task.id, DATE).status);
    }

    @Test
    public void skipClosesTheRunningSession() {
        repository.startTaskSync(task.id, DATE, false);

        LifecycleResult result = repository.skipTaskSync(task.id, DATE);

        assertTrue(result.isSuccess());
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskEntity.STATUS_SKIPPED, completion(task.id, DATE).status);
        TaskTimeSessionEntity session = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).get(0);
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, session.state);
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_SKIPPED));
    }

    @Test
    public void cancelClosesSessionAndKeepsAllHistory() {
        repository.startTaskSync(task.id, DATE, false);

        LifecycleResult result = repository.cancelTaskSync(task.id, DATE, "OTHER", "no time");

        assertTrue(result.isSuccess());
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskEntity.STATUS_CANCELLED, completion(task.id, DATE).status);
        assertFalse(completion(task.id, DATE).cancelledAt.isEmpty());
        assertEquals(TaskEntity.STATUS_CANCELLED, db.taskDao().getByIdSync(task.id).status);
        assertEquals(1, db.taskTimeSessionDao().countSync());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_CANCELLED));
        assertEquals("OTHER", events(task.id).get(0).reasonCode);
        assertEquals("no time", events(task.id).get(0).reasonText);
    }

    @Test
    public void nextActionIsStoredPerOccurrenceAndOnlyLoggedWhenChanged() {
        TaskEntity daily = insertTask("Daily", TaskEntity.TYPE_RECURRING, categoryId,
                DATE.minusDays(3));

        assertTrue(repository.setNextActionSync(daily.id, DATE, "A").isSuccess());
        assertTrue(repository.setNextActionSync(daily.id, DATE.plusDays(1), "B").isSuccess());
        assertEquals("A", completion(daily.id, DATE).nextAction);
        assertEquals("B", completion(daily.id, DATE.plusDays(1)).nextAction);
        assertEquals(2, countEvents(daily.id, TaskActivityEventEntity.TYPE_NOTE_ADDED));

        assertTrue(repository.setNextActionSync(daily.id, DATE, "A").isSuccess());
        assertEquals(2, countEvents(daily.id, TaskActivityEventEntity.TYPE_NOTE_ADDED));

        assertTrue(repository.setNextActionSync(daily.id, DATE, "A2").isSuccess());
        assertEquals("A2", completion(daily.id, DATE).nextAction);
        assertEquals(3, countEvents(daily.id, TaskActivityEventEntity.TYPE_NOTE_ADDED));
    }

    @Test
    public void correctionKeepsOriginalAndCountsOnlyReplacement() {
        repository.startTaskSync(task.id, DATE, false);
        repository.pauseTaskSync(task.id, DATE, "", "");
        TaskTimeSessionEntity original = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).get(0);
        long start = original.startedAtEpochMillis + 1_000L;
        long end = start + 60_000L;

        LifecycleResult first = repository.correctSessionSync(original.id, start, end, "fixed");

        assertTrue(first.isSuccess());
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(original.id);
        assertEquals(TaskTimeSessionEntity.STATE_CORRECTED, stored.state);
        assertTrue(stored.supersededBySessionId > 0L);
        List<TaskTimeSessionEntity> rows = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString());
        assertEquals(2, rows.size());
        TaskTimeSessionEntity correction = rows.get(1);
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, correction.state);
        assertEquals(TaskTimeSessionEntity.SOURCE_CORRECTION, correction.source);
        assertEquals(original.id, correction.correctedSessionId);
        assertEquals(60L, TimeTrackingEngine.totalSeconds(rows, end));
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_SESSION_CORRECTED));

        assertTrue(repository.correctSessionSync(original.id, start, end, "fixed").isSuccess());
        assertEquals(2, rows.size());
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());

        assertFalse(repository.correctSessionSync(original.id, start, end + 1L, "other")
                .isSuccess());
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
    }

    @Test
    public void correctingInterruptedSessionLeavesOriginalExcluded() {
        TaskTimeSessionEntity interrupted = TaskTimeSessionEntity.running(
                task.id, DATE.toString(), 1_000L, BOOT_COUNT);
        interrupted.state = TaskTimeSessionEntity.STATE_INTERRUPTED;
        interrupted.activeSlot = null;
        interrupted.id = db.taskTimeSessionDao().insert(interrupted);

        assertTrue(repository.correctSessionSync(
                interrupted.id, 2_000L, 62_000L, "recovered").isSuccess());

        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(interrupted.id);
        assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(stored, 1_000_000L));
        assertEquals(60L, TimeTrackingEngine.totalSeconds(
                db.taskTimeSessionDao().getForOccurrenceSync(task.id, DATE.toString()),
                1_000_000L));
    }

    @Test
    public void manualSessionIsClosedAndNeverGrabsTheActiveSlot() {
        long start = 1_000L;
        long end = 121_000L;

        LifecycleResult result = repository.addManualSessionSync(
                task.id, DATE, start, end, "offline");

        assertTrue(result.isSuccess());
        TaskTimeSessionEntity manual = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).get(0);
        assertEquals(TaskTimeSessionEntity.SOURCE_MANUAL, manual.source);
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, manual.state);
        assertNull(manual.activeSlot);
        assertEquals(120L, manual.durationSeconds);
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertFalse(repository.addManualSessionSync(task.id, DATE, end, start, "")
                .isSuccess());
    }

    @Test
    public void doLaterKeepsDeadlineAndDeduplicatesExactReminder() {
        LocalDateTime trigger = LocalDateTime.of(2026, 5, 20, 18, 0);

        assertTrue(repository.doLaterSync(
                task.id, DATE, trigger, "NEED_INFO", "waiting").isSuccess());

        assertEquals(task.dueDate, db.taskDao().getByIdSync(task.id).dueDate);
        assertEquals(1, db.taskPostponementDao().countForTask(task.id));
        assertEquals(1, db.taskReminderDao().getPendingSync().size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_POSTPONED));

        assertTrue(repository.doLaterSync(
                task.id, DATE, trigger, "NEED_INFO", "waiting").isSuccess());
        assertEquals(1, db.taskPostponementDao().countForTask(task.id));
        assertEquals(1, db.taskReminderDao().getPendingSync().size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_POSTPONED));
    }

    @Test
    public void dismissReminderNeverChangesTaskStatusAndIsIdempotent() {
        LocalDateTime trigger = LocalDateTime.of(2026, 5, 20, 18, 0);
        repository.doLaterSync(task.id, DATE, trigger, "", "");

        assertTrue(repository.dismissReminderSync(task.id, DATE).isSuccess());

        List<TaskReminderEntity> reminders = db.taskReminderDao().getForTaskSync(task.id);
        assertEquals(TaskReminderEntity.STATUS_DISMISSED, reminders.get(0).status);
        assertEquals(TaskEntity.STATUS_TODO, db.taskDao().getByIdSync(task.id).status);
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_REMINDER_DISMISSED));

        assertTrue(repository.dismissReminderSync(task.id, DATE).isSuccess());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_REMINDER_DISMISSED));
    }

    @Test
    public void overdueReviewIsRecordedOncePerOccurrence() {
        assertTrue(repository.reviewOverdueSync(task.id, DATE, "NO_TIME",
                "busy day", TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE).isSuccess());

        assertNotNull(db.taskOverdueReviewDao().getForOccurrenceSync(task.id, DATE.toString()));
        assertFalse(completion(task.id, DATE).overduePromptedAt.isEmpty());
        assertTrue(db.taskOverdueReviewDao().existsForOccurrence(task.id, DATE.toString()));

        assertTrue(repository.reviewOverdueSync(task.id, DATE, "NO_TIME",
                "busy day", TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE).isSuccess());
        assertEquals(1, db.taskOverdueReviewDao().getAllSync().size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
    }

    @Test
    public void firstUnreviewedOverdueSkipsReviewedOccurrences() {
        task.isArchived = true;
        db.taskDao().update(task);
        LocalDate yesterday = LocalDate.now().minusDays(1);
        TaskEntity overdue = insertTask("Overdue", TaskEntity.TYPE_ONE_TIME, categoryId,
                yesterday);
        overdue.dueDate = yesterday.toString();
        db.taskDao().update(overdue);

        OverdueReviewCandidate candidate = repository.firstUnreviewedOverdue();
        assertNotNull(candidate);
        assertEquals(overdue.id, candidate.taskId);
        assertEquals(yesterday, candidate.occurrenceDate);

        repository.reviewOverdueSync(overdue.id, yesterday, "OTHER", "",
                TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE);
        assertNull(repository.firstUnreviewedOverdue());
    }

    @Test
    public void activeTimerExposesTaskOccurrenceAndNextAction() {
        repository.setNextActionSync(task.id, DATE, "Next step");
        repository.startTaskSync(task.id, DATE, false);

        ActiveTimer timer = repository.getActiveTimerSync();

        assertNotNull(timer);
        assertEquals(task.id, timer.taskId);
        assertEquals(task.title, timer.taskTitle);
        assertEquals(DATE.toString(), timer.occurrenceDate);
        assertEquals("Next step", timer.nextAction);
        assertTrue(timer.startedAtEpochMillis > 0L);
        assertEquals(db.taskTimeSessionDao().getActiveSync().id, timer.sessionId);
    }

    @Test
    public void sessionHistoryIsScopedToTheRequestedOccurrence() throws Exception {
        LocalDate historical = DATE.minusDays(2);
        db.taskTimeSessionDao().insert(TaskTimeSessionEntity.closed(
                task.id, historical.toString(), 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_MANUAL, BOOT_COUNT));
        db.taskTimeSessionDao().insert(TaskTimeSessionEntity.closed(
                task.id, DATE.toString(), 2_000L, 62_000L,
                TaskTimeSessionEntity.SOURCE_MANUAL, BOOT_COUNT));

        List<TaskTimeSessionEntity> historicalRows = awaitValue(
                repository.observeSessions(task.id, historical));
        List<TaskTimeSessionEntity> currentRows = awaitValue(
                repository.observeSessions(task.id, DATE));

        assertEquals(1, historicalRows.size());
        assertEquals(historical.toString(), historicalRows.get(0).occurrenceDate);
        assertEquals(1, currentRows.size());
        assertEquals(DATE.toString(), currentRows.get(0).occurrenceDate);
    }

    @Test
    public void correctionAcrossMidnightKeepsTheOriginalOccurrenceDate() {
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        long originalStart = DATE.atTime(23, 30).atZone(zone).toInstant().toEpochMilli();
        long originalEnd = DATE.atTime(23, 50).atZone(zone).toInstant().toEpochMilli();
        TaskTimeSessionEntity original = TaskTimeSessionEntity.closed(
                task.id, DATE.toString(), originalStart, originalEnd,
                TaskTimeSessionEntity.SOURCE_AUTO, BOOT_COUNT);
        original.id = db.taskTimeSessionDao().insert(original);

        long correctedStart = DATE.atTime(23, 45).atZone(zone).toInstant().toEpochMilli();
        long correctedEnd = DATE.plusDays(1).atTime(0, 30)
                .atZone(zone).toInstant().toEpochMilli();

        assertTrue(repository.correctSessionSync(
                original.id, correctedStart, correctedEnd, "overnight").isSuccess());

        List<TaskTimeSessionEntity> rows = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString());
        assertEquals(2, rows.size());
        TaskTimeSessionEntity correction = rows.get(1);
        assertEquals(DATE.toString(), correction.occurrenceDate);
        assertEquals(correctedStart, correction.startedAtEpochMillis);
        assertEquals(correctedEnd, correction.endedAtEpochMillis);

        java.time.LocalDateTime start = java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(correction.startedAtEpochMillis), zone);
        java.time.LocalDateTime end = java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(correction.endedAtEpochMillis), zone);
        assertEquals(DATE, start.toLocalDate());
        assertEquals(DATE.plusDays(1), end.toLocalDate());
    }

    @Test
    public void invalidTransitionWritesNothing() {
        LifecycleResult pause = repository.pauseTaskSync(task.id, DATE, "", "");
        assertFalse(pause.isSuccess());
        assertNull(completion(task.id, DATE));
        assertEquals(0, db.taskTimeSessionDao().countSync());
        assertEquals(0, events(task.id).size());

        repository.completeTaskSync(task.id, DATE, "");
        LifecycleResult invalidStart = repository.startTaskSync(task.id, DATE, false);
        assertFalse(invalidStart.isSuccess());
        assertEquals(TaskEntity.STATUS_DONE, completion(task.id, DATE).status);
        assertEquals(0, db.taskTimeSessionDao().countSync());
    }

    private static <T> T awaitValue(LiveData<T> liveData) throws InterruptedException {
        final Object[] value = new Object[1];
        final CountDownLatch latch = new CountDownLatch(1);
        Observer<T> observer = new Observer<T>() {
            @Override
            public void onChanged(T item) {
                value[0] = item;
                latch.countDown();
            }
        };
        liveData.observeForever(observer);
        try {
            if (!latch.await(3, TimeUnit.SECONDS)) {
                throw new AssertionError("LiveData value was never delivered");
            }
        } finally {
            liveData.removeObserver(observer);
        }
        @SuppressWarnings("unchecked")
        T result = (T) value[0];
        return result;
    }
}

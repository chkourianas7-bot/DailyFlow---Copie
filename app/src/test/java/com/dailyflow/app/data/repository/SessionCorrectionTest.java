package com.dailyflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.utils.TimeTrackingEngine;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.List;

/**
 * Task 12 append-only correction rules. History must never be rewritten; a correction
 * inserts a linked replacement and the original row keeps its original timestamps.
 */
@RunWith(RobolectricTestRunner.class)
public class SessionCorrectionTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final int BOOT_COUNT = 3;

    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private TaskEntity task;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repository = new TaskLifecycleRepository(context, db, () -> BOOT_COUNT);
        long categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        TaskEntity entity = new TaskEntity();
        entity.categoryId = categoryId;
        entity.title = "Correction task";
        entity.taskType = TaskEntity.TYPE_ONE_TIME;
        entity.repeatRule = "NONE";
        entity.startDate = DATE.toString();
        entity.status = TaskEntity.STATUS_TODO;
        entity.createdAt = "2026-05-01T08:00:00";
        entity.id = db.taskDao().insert(entity);
        task = entity;
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void correctionKeepsOriginalAndInsertsReplacement() {
        TaskTimeSessionEntity original = closedSession(1_000L, 61_000L);
        original.id = db.taskTimeSessionDao().insert(original);

        LifecycleResult result = repository.correctSessionSync(
                original.id, 1_000L, 121_000L, "forgot to stop");

        assertTrue(result.isSuccess());
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(original.id);
        assertEquals(TaskTimeSessionEntity.STATE_CORRECTED, stored.state);
        assertEquals(1_000L, stored.startedAtEpochMillis);
        assertEquals(61_000L, stored.endedAtEpochMillis);
        assertTrue(stored.supersededBySessionId > 0L);

        TaskTimeSessionEntity replacement =
                db.taskTimeSessionDao().getByIdSync(stored.supersededBySessionId);
        assertNotNull(replacement);
        assertEquals(TaskTimeSessionEntity.SOURCE_CORRECTION, replacement.source);
        assertEquals(original.id, replacement.correctedSessionId);
        assertEquals(120L, replacement.durationSeconds);
        assertEquals("forgot to stop", replacement.note);
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
    }

    @Test
    public void correctionAppendsOneActivityEvent() {
        TaskTimeSessionEntity original = closedSession(1_000L, 61_000L);
        original.id = db.taskTimeSessionDao().insert(original);

        assertTrue(repository.correctSessionSync(
                original.id, 1_000L, 121_000L, "forgot to stop").isSuccess());

        List<TaskActivityEventEntity> events =
                db.taskActivityEventDao().getForTaskSync(task.id);
        assertEquals(1, events.size());
        assertEquals(TaskActivityEventEntity.TYPE_SESSION_CORRECTED, events.get(0).type);
        assertEquals("forgot to stop", events.get(0).reasonText);
        assertEquals(DATE.toString(), events.get(0).occurrenceDate);
    }

    @Test
    public void identicalCorrectionIsIdempotentButDifferentValuesAreRejected() {
        TaskTimeSessionEntity original = closedSession(1_000L, 61_000L);
        original.id = db.taskTimeSessionDao().insert(original);
        repository.correctSessionSync(original.id, 1_000L, 121_000L, "fixed");

        assertTrue(repository.correctSessionSync(
                original.id, 1_000L, 121_000L, "fixed").isSuccess());
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertEquals(1, db.taskActivityEventDao().countForTask(task.id));

        assertFalse(repository.correctSessionSync(
                original.id, 2_000L, 122_000L, "different").isSuccess());
        assertEquals(2, db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).size());
        assertEquals(1, db.taskActivityEventDao().countForTask(task.id));
    }

    @Test
    public void runningSessionMustBePausedBeforeCorrection() {
        repository.startTaskSync(task.id, DATE, false);
        TaskTimeSessionEntity running = db.taskTimeSessionDao().getActiveSync();
        assertNotNull(running);

        LifecycleResult result = repository.correctSessionSync(
                running.id, running.startedAtEpochMillis,
                running.startedAtEpochMillis + 60_000L, "too early");

        assertFalse(result.isSuccess());
        assertEquals("session-running", result.message);
        assertEquals(1, db.taskTimeSessionDao().countSync());
        for (TaskActivityEventEntity event :
                db.taskActivityEventDao().getForTaskSync(task.id)) {
            assertFalse(TaskActivityEventEntity.TYPE_SESSION_CORRECTED.equals(event.type));
        }
        TaskTimeSessionEntity stillRunning = db.taskTimeSessionDao().getActiveSync();
        assertNotNull(stillRunning);
        assertEquals(TaskTimeSessionEntity.STATE_RUNNING, stillRunning.state);
    }

    @Test
    public void interruptedSessionStaysExcludedUntilItsCorrectionCounts() {
        TaskTimeSessionEntity interrupted = TaskTimeSessionEntity.running(
                task.id, DATE.toString(), 1_000L, BOOT_COUNT);
        interrupted.state = TaskTimeSessionEntity.STATE_INTERRUPTED;
        interrupted.activeSlot = null;
        interrupted.id = db.taskTimeSessionDao().insert(interrupted);

        assertEquals(0L, TimeTrackingEngine.totalSeconds(
                db.taskTimeSessionDao().getForOccurrenceSync(task.id, DATE.toString()),
                1_000_000L));

        assertTrue(repository.correctSessionSync(
                interrupted.id, 2_000L, 62_000L, "recovered").isSuccess());

        TaskTimeSessionEntity stored =
                db.taskTimeSessionDao().getByIdSync(interrupted.id);
        assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(stored, 1_000_000L));
        assertEquals(60L, TimeTrackingEngine.totalSeconds(
                db.taskTimeSessionDao().getForOccurrenceSync(task.id, DATE.toString()),
                1_000_000L));
    }

    @Test
    public void manualSessionIsClosedAndNeverGrabsTheActiveSlot() {
        LifecycleResult result = repository.addManualSessionSync(
                task.id, DATE, 1_000L, 121_000L, "offline");

        assertTrue(result.isSuccess());
        TaskTimeSessionEntity manual = db.taskTimeSessionDao()
                .getForOccurrenceSync(task.id, DATE.toString()).get(0);
        assertEquals(TaskTimeSessionEntity.SOURCE_MANUAL, manual.source);
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, manual.state);
        assertNull(manual.activeSlot);
        assertEquals(120L, manual.durationSeconds);
        assertNull(db.taskTimeSessionDao().getActiveSync());

        assertFalse(repository.addManualSessionSync(
                task.id, DATE, 121_000L, 1_000L, "reversed").isSuccess());
    }

    private TaskTimeSessionEntity closedSession(long startMillis, long endMillis) {
        return TaskTimeSessionEntity.closed(
                task.id, DATE.toString(), startMillis, endMillis,
                TaskTimeSessionEntity.SOURCE_AUTO, BOOT_COUNT);
    }
}

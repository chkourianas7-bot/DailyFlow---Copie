package com.dailyflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.utils.TimeTrackingEngine;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class TimeTrackingRecoveryTest {

    private static final String DATE = "2026-05-20";

    private AppDatabase db;
    private TaskEntity task;
    private TaskTimeSessionEntity session;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        long categoryId = db.categoryDao().insert(
                new CategoryEntity("Home", "#258B55", "home", "2026-05-01T08:00:00"));
        task = new TaskEntity();
        task.categoryId = categoryId;
        task.title = "Task";
        task.startDate = DATE;
        task.status = TaskEntity.STATUS_IN_PROGRESS;
        task.id = db.taskDao().insert(task);
        session = TaskTimeSessionEntity.running(task.id, DATE, 1_000L, 1);
        session.id = db.taskTimeSessionDao().insert(session);
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void rebootMarksRunningSessionInterruptedWithoutCountingTime() {
        TimeTrackingRecovery recovery = new TimeTrackingRecovery(db, () -> 2);

        int changed = recovery.recover();

        assertEquals(1, changed);
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(session.id);
        assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
        assertNull(stored.activeSlot);
        assertEquals(1_000L, stored.startedAtEpochMillis);
        assertEquals(0L, TimeTrackingEngine.sessionSeconds(stored, 10_000L));
        assertNull(db.taskTimeSessionDao().getActiveSync());
    }

    @Test
    public void sameBootKeepsTheTimerRunning() {
        TimeTrackingRecovery recovery = new TimeTrackingRecovery(db, () -> 1);

        int changed = recovery.recover();

        assertEquals(0, changed);
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(session.id);
        assertEquals(TaskTimeSessionEntity.STATE_RUNNING, stored.state);
        assertEquals(Integer.valueOf(1), stored.activeSlot);
    }

    @Test
    public void terminalOccurrenceNeverKeepsRunningTime() {
        TaskCompletionEntity completion = new TaskCompletionEntity(
                task.id, DATE, TaskEntity.STATUS_DONE, "2026-05-20T10:00:00");
        db.completionDao().upsert(completion);

        int changed = new TimeTrackingRecovery(db, () -> 1).recover();

        assertEquals(1, changed);
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(session.id);
        assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
        assertNull(stored.activeSlot);
    }

    @Test
    public void recoveryIsIdempotent() {
        TimeTrackingRecovery recovery = new TimeTrackingRecovery(db, () -> 2);

        assertEquals(1, recovery.recover());
        assertEquals(0, recovery.recover());

        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(session.id);
        assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
    }

    @Test
    public void closedHistoryIsNeverRewritten() {
        TaskTimeSessionEntity closed = TaskTimeSessionEntity.closed(
                task.id, DATE, 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, 1);
        closed.id = db.taskTimeSessionDao().insert(closed);
        db.taskTimeSessionDao().update(closed);

        int changed = new TimeTrackingRecovery(db, () -> 2).recover();

        assertEquals(1, changed);
        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(closed.id);
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, stored.state);
        assertEquals(61_000L, stored.endedAtEpochMillis);
        assertEquals(60L, stored.durationSeconds);
    }

    @Test
    public void unknownBootCountNeverMarksASessionInterrupted() {
        TimeTrackingRecovery recovery = new TimeTrackingRecovery(db, () -> 0);

        assertEquals(0, recovery.recover());

        TaskTimeSessionEntity stored = db.taskTimeSessionDao().getByIdSync(session.id);
        assertEquals(TaskTimeSessionEntity.STATE_RUNNING, stored.state);
    }
}

package com.dailyflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.dailyflow.app.data.model.LifecycleResult;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Task 12 typed notes and activity timeline coverage. Notes are append-only, produce one
 * NOTE_ADDED event, and both read paths stay scoped to the requested task.
 */
@RunWith(RobolectricTestRunner.class)
public class TaskNoteTimelineTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final String[] NOTE_TYPES = {
            TaskNoteEntity.TYPE_PROGRESS,
            TaskNoteEntity.TYPE_BLOCKER,
            TaskNoteEntity.TYPE_IMPORTANT,
            TaskNoteEntity.TYPE_DELAY_REASON,
            TaskNoteEntity.TYPE_NEXT_ACTION,
            TaskNoteEntity.TYPE_COMPLETION
    };

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private long categoryId;
    private TaskEntity task;
    private TaskEntity otherTask;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repository = new TaskLifecycleRepository(context, db, () -> 4);
        categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        task = insertTask("Primary task");
        otherTask = insertTask("Other task");
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void allSixNoteTypesPersistWithTypeContentAndOccurrence() {
        for (String type : NOTE_TYPES) {
            assertTrue(repository.addNoteSync(
                    task.id, DATE, type, "content for " + type).isSuccess());
        }

        List<TaskNoteEntity> notes = db.taskNoteDao().getForTaskSync(task.id);
        assertEquals(6, notes.size());
        Map<String, TaskNoteEntity> byType = new HashMap<>();
        for (TaskNoteEntity note : notes) {
            byType.put(note.type, note);
        }
        for (String type : NOTE_TYPES) {
            TaskNoteEntity stored = byType.get(type);
            assertNotNull("Missing note type " + type, stored);
            assertEquals("content for " + type, stored.content);
            assertEquals(DATE.toString(), stored.occurrenceDate);
            assertFalse(stored.createdAt.isEmpty());
            assertFalse(stored.updatedAt.isEmpty());
        }
    }

    @Test
    public void addingNoteCreatesExactlyOneNoteAddedEvent() {
        assertTrue(repository.addNoteSync(
                task.id, DATE, TaskNoteEntity.TYPE_BLOCKER, "  waiting on API  ").isSuccess());

        List<TaskActivityEventEntity> events = db.taskActivityEventDao()
                .getForTaskSync(task.id);
        assertEquals(1, events.size());
        TaskActivityEventEntity event = events.get(0);
        assertEquals(TaskActivityEventEntity.TYPE_NOTE_ADDED, event.type);
        assertEquals(TaskNoteEntity.TYPE_BLOCKER, event.reasonCode);
        assertEquals("waiting on API", event.reasonText);
        assertEquals(DATE.toString(), event.occurrenceDate);
        assertEquals(task.id, event.taskId);

        assertTrue(repository.addNoteSync(
                task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, "draft ready").isSuccess());
        List<TaskActivityEventEntity> afterSecond = db.taskActivityEventDao()
                .getForTaskSync(task.id);
        assertEquals(2, afterSecond.size());
        for (TaskActivityEventEntity row : afterSecond) {
            assertEquals(TaskActivityEventEntity.TYPE_NOTE_ADDED, row.type);
        }
    }

    @Test
    public void observeNotesAndEventsReturnOnlyTheRequestedTask() throws Exception {
        repository.addNoteSync(task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, "mine");
        repository.addNoteSync(otherTask.id, DATE, TaskNoteEntity.TYPE_IMPORTANT, "theirs");

        List<TaskNoteEntity> notes = awaitValue(repository.observeNotes(task.id));
        assertEquals(1, notes.size());
        assertEquals("mine", notes.get(0).content);
        assertEquals(task.id, notes.get(0).taskId);

        List<TaskActivityEventEntity> events = awaitValue(repository.observeEvents(task.id));
        assertEquals(1, events.size());
        assertEquals(TaskActivityEventEntity.TYPE_NOTE_ADDED, events.get(0).type);
        assertEquals("mine", events.get(0).reasonText);
        assertEquals(task.id, events.get(0).taskId);

        List<TaskNoteEntity> otherNotes = awaitValue(repository.observeNotes(otherTask.id));
        assertEquals(1, otherNotes.size());
        assertEquals("theirs", otherNotes.get(0).content);
        assertEquals(otherTask.id, otherNotes.get(0).taskId);
        List<TaskActivityEventEntity> otherEvents =
                awaitValue(repository.observeEvents(otherTask.id));
        assertEquals(1, otherEvents.size());
        assertEquals("theirs", otherEvents.get(0).reasonText);
        assertEquals(otherTask.id, otherEvents.get(0).taskId);
    }

    @Test
    public void timelineIsNewestFirstWithDeterministicTieBreak() throws Exception {
        insertEvent(task.id, TaskActivityEventEntity.TYPE_CREATED,
                "2026-05-20T09:00:00");
        long firstTie = insertEvent(task.id, TaskActivityEventEntity.TYPE_STARTED,
                "2026-05-20T10:00:00");
        long secondTie = insertEvent(task.id, TaskActivityEventEntity.TYPE_PAUSED,
                "2026-05-20T10:00:00");
        insertEvent(task.id, TaskActivityEventEntity.TYPE_RESUMED,
                "2026-05-20T11:00:00");

        List<TaskActivityEventEntity> events = awaitValue(repository.observeEvents(task.id));

        assertEquals(4, events.size());
        assertEquals(TaskActivityEventEntity.TYPE_RESUMED, events.get(0).type);
        assertEquals(TaskActivityEventEntity.TYPE_PAUSED, events.get(1).type);
        assertEquals(TaskActivityEventEntity.TYPE_STARTED, events.get(2).type);
        assertEquals(TaskActivityEventEntity.TYPE_CREATED, events.get(3).type);
        assertTrue(secondTie > firstTie);
        assertEquals(secondTie, events.get(1).id);
        assertEquals(firstTie, events.get(2).id);
    }

    @Test
    public void emptyOrUnknownNoteInputIsHandledConsistently() {
        assertFalse(repository.addNoteSync(task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, "")
                .isSuccess());
        assertFalse(repository.addNoteSync(task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, null)
                .isSuccess());
        assertFalse(repository.addNoteSync(task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, "   ")
                .isSuccess());

        LifecycleResult invalid = repository.addNoteSync(
                task.id, DATE, TaskNoteEntity.TYPE_PROGRESS, "");
        assertEquals("empty-note", invalid.message);
        assertEquals(0, db.taskNoteDao().countSync());
        assertEquals(0, db.taskActivityEventDao().countForTask(task.id));

        assertTrue(repository.addNoteSync(
                task.id, DATE, "NOT_A_REAL_TYPE", "  falls back  ").isSuccess());
        List<TaskNoteEntity> notes = db.taskNoteDao().getForTaskSync(task.id);
        assertEquals(1, notes.size());
        assertEquals(TaskNoteEntity.TYPE_PROGRESS, notes.get(0).type);
        assertEquals("falls back", notes.get(0).content);
        assertEquals(1, db.taskActivityEventDao().countForTask(task.id));
    }

    private TaskEntity insertTask(String title) {
        TaskEntity entity = new TaskEntity();
        entity.categoryId = categoryId;
        entity.title = title;
        entity.taskType = TaskEntity.TYPE_ONE_TIME;
        entity.repeatRule = "NONE";
        entity.startDate = DATE.toString();
        entity.status = TaskEntity.STATUS_TODO;
        entity.createdAt = "2026-05-01T08:00:00";
        entity.id = db.taskDao().insert(entity);
        return entity;
    }

    private long insertEvent(long taskId, String type, String createdAt) {
        TaskActivityEventEntity event = new TaskActivityEventEntity();
        event.taskId = taskId;
        event.occurrenceDate = DATE.toString();
        event.type = type;
        event.createdAt = createdAt;
        return db.taskActivityEventDao().insert(event);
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

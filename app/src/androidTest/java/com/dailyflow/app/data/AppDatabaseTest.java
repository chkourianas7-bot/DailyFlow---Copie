package com.dailyflow.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.dailyflow.app.data.dao.CategoryDao;
import com.dailyflow.app.data.dao.DailyNoteDao;
import com.dailyflow.app.data.dao.TaskActivityEventDao;
import com.dailyflow.app.data.dao.TaskCompletionDao;
import com.dailyflow.app.data.dao.TaskDao;
import com.dailyflow.app.data.dao.TaskNoteDao;
import com.dailyflow.app.data.dao.TaskTimeSessionDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseTest {

    private AppDatabase database;
    private CategoryDao categoryDao;
    private TaskDao taskDao;
    private TaskCompletionDao completionDao;
    private DailyNoteDao noteDao;
    private TaskTimeSessionDao sessionDao;
    private TaskActivityEventDao eventDao;
    private TaskNoteDao taskNoteDao;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        categoryDao = database.categoryDao();
        taskDao = database.taskDao();
        completionDao = database.completionDao();
        noteDao = database.noteDao();
        sessionDao = database.taskTimeSessionDao();
        eventDao = database.taskActivityEventDao();
        taskNoteDao = database.taskNoteDao();
    }

    @After
    public void tearDown() {
        database.close();
    }

    private CategoryEntity insertCategory(String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "home",
                "2026-05-01T08:00:00");
        category.id = categoryDao.insert(category);
        return category;
    }

    private TaskEntity insertTask(long categoryId, String title) {
        TaskEntity task = new TaskEntity();
        task.categoryId = categoryId;
        task.title = title;
        task.taskType = TaskEntity.TYPE_RECURRING;
        task.repeatRule = "DAILY";
        task.startDate = "2026-05-01";
        task.createdAt = "2026-05-01T08:00:00";
        task.id = taskDao.insert(task);
        return task;
    }

    @Test
    public void completionIsUniquePerTaskAndDate() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Read");

        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-20",
                TaskEntity.STATUS_TODO, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-20",
                TaskEntity.STATUS_DONE, "2026-05-20T09:00:00"));

        TaskCompletionEntity stored = completionDao.getForDateSync(task.id, "2026-05-20");
        assertNotNull(stored);
        assertEquals(TaskEntity.STATUS_DONE, stored.status);
        assertEquals(1, completionDao.getAllSync().size());
    }

    @Test
    public void deletingTaskCascadesItsCompletionHistory() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Read");
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-20",
                TaskEntity.STATUS_DONE, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-21",
                TaskEntity.STATUS_DONE, ""));

        taskDao.deleteById(task.id);

        assertEquals(0, completionDao.getAllSync().size());
    }

    @Test
    public void categoryWithTasksCannotBeDeletedDirectly() {
        CategoryEntity category = insertCategory("Home");
        insertTask(category.id, "Read");

        assertThrows(SQLiteConstraintException.class, () -> categoryDao.delete(category));
    }

    @Test
    public void notesAreUniquePerDate() {
        noteDao.upsert(new DailyNoteEntity("2026-05-20", "First", "2026-05-20T09:00:00"));
        noteDao.upsert(new DailyNoteEntity("2026-05-20", "Second", "2026-05-20T10:00:00"));

        DailyNoteEntity note = noteDao.getByDateSync("2026-05-20");
        assertNotNull(note);
        assertEquals("Second", note.content);
        assertEquals(1, noteDao.countSync());
    }

    @Test
    public void recurrenceChangesKeepHistoricalCompletionRows() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Read");
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-18",
                TaskEntity.STATUS_DONE, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-19",
                TaskEntity.STATUS_DONE, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-20",
                TaskEntity.STATUS_IN_PROGRESS, ""));

        task.repeatRule = "WEEKENDS";
        taskDao.update(task);

        assertEquals(3, completionDao.getAllSync().size());
        assertEquals(TaskEntity.STATUS_DONE,
                completionDao.getForDateSync(task.id, "2026-05-18").status);
        assertEquals(TaskEntity.STATUS_IN_PROGRESS,
                completionDao.getForDateSync(task.id, "2026-05-20").status);
    }

    @Test
    public void tasksCanBeReassignedBetweenCategories() {
        CategoryEntity home = insertCategory("Home");
        CategoryEntity work = insertCategory("Work");
        TaskEntity task = insertTask(home.id, "Read");

        taskDao.reassignCategory(home.id, work.id);

        assertEquals(0, taskDao.countByCategorySync(home.id));
        assertEquals(1, taskDao.countByCategorySync(work.id));
        assertEquals(work.id, taskDao.getByIdSync(task.id).categoryId);
    }

    @Test
    public void completionQueriesUseIsoDateRange() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Read");
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-01",
                TaskEntity.STATUS_DONE, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-15",
                TaskEntity.STATUS_DONE, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-06-01",
                TaskEntity.STATUS_DONE, ""));

        assertEquals(2, completionDao.getBetweenSync("2026-05-01", "2026-05-31").size());
        assertEquals(1, completionDao.getForDateListSync("2026-05-15").size());
        assertEquals(LocalDate.of(2026, 5, 15).toString(),
                completionDao.getForDateListSync("2026-05-15").get(0).date);
    }

    @Test
    public void onlyOneActiveTimerIsAllowed() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Focus");

        sessionDao.insert(TaskTimeSessionEntity.running(
                task.id, "2026-05-20", 1_000L, 1));

        assertThrows(SQLiteConstraintException.class, () -> sessionDao.insert(
                TaskTimeSessionEntity.running(task.id, "2026-05-20", 2_000L, 1)));
        assertNotNull(sessionDao.getActiveSync());
        assertEquals(1, sessionDao.getRunningSync().size());
    }

    @Test
    public void closedSessionsAllowManyNullActiveSlots() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Focus");

        sessionDao.insert(TaskTimeSessionEntity.closed(
                task.id, "2026-05-19", 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, 1));
        sessionDao.insert(TaskTimeSessionEntity.closed(
                task.id, "2026-05-20", 2_000L, 62_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, 1));

        assertNull(sessionDao.getActiveSync());
        assertEquals(2, sessionDao.getForOccurrenceSync(task.id, "2026-05-19").size()
                + sessionDao.getForOccurrenceSync(task.id, "2026-05-20").size());
        assertEquals(60L, sessionDao.getForOccurrenceSync(
                task.id, "2026-05-19").get(0).durationSeconds);
    }

    @Test
    public void deletingTaskCascadesLifecycleRows() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Focus");

        sessionDao.insert(TaskTimeSessionEntity.closed(
                task.id, "2026-05-20", 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, 1));
        TaskActivityEventEntity event = new TaskActivityEventEntity();
        event.taskId = task.id;
        event.occurrenceDate = "2026-05-20";
        event.type = TaskActivityEventEntity.TYPE_STARTED;
        event.createdAt = "2026-05-20T09:00:00";
        eventDao.insert(event);
        TaskNoteEntity note = new TaskNoteEntity();
        note.taskId = task.id;
        note.occurrenceDate = "2026-05-20";
        note.content = "Progress";
        note.createdAt = "2026-05-20T09:10:00";
        taskNoteDao.insert(note);

        taskDao.deleteById(task.id);

        assertEquals(0, sessionDao.countSync());
        assertEquals(0, eventDao.countForTask(task.id));
        assertEquals(0, taskNoteDao.countSync());
    }

    @Test
    public void pausedAndCancelledOccurrencesAreStored() {
        CategoryEntity category = insertCategory("Home");
        TaskEntity task = insertTask(category.id, "Focus");

        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-20",
                TaskEntity.STATUS_PAUSED, ""));
        completionDao.upsert(new TaskCompletionEntity(task.id, "2026-05-21",
                TaskEntity.STATUS_CANCELLED, ""));

        assertEquals(TaskEntity.STATUS_PAUSED,
                completionDao.getForDateSync(task.id, "2026-05-20").status);
        assertEquals(TaskEntity.STATUS_CANCELLED,
                completionDao.getForDateSync(task.id, "2026-05-21").status);
    }
}

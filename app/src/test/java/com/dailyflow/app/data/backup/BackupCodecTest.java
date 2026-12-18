package com.dailyflow.app.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class BackupCodecTest {

    private BackupData sample() {
        BackupData data = new BackupData();
        data.exportedAt = "2026-05-20T09:00:00";
        data.settings.put("theme", "dark");
        data.settings.put("displayName", "Sam");

        CategoryEntity category = new CategoryEntity("Home", "#9671C8", "home",
                "2026-05-01T08:00:00");
        category.id = 1;
        data.categories.add(category);

        TaskEntity task = new TaskEntity();
        task.id = 5;
        task.categoryId = 1;
        task.title = "Read";
        task.description = "A chapter";
        task.taskType = TaskEntity.TYPE_RECURRING;
        task.repeatRule = "DAYS:MONDAY,WEDNESDAY";
        task.status = TaskEntity.STATUS_IN_PROGRESS;
        task.reminderEnabled = true;
        task.reminderTime = "09:30";
        task.reminderType = TaskEntity.REMINDER_ALARM;
        task.alarmSound = "content://sounds/alarm";
        task.notificationSound = "beep";
        task.startDate = "2026-05-01";
        task.dueDate = "2026-06-01";
        task.isFavorite = true;
        task.createdAt = "2026-05-01T08:00:00";
        data.tasks.add(task);

        data.completions.add(new TaskCompletionEntity(5, "2026-05-19",
                TaskEntity.STATUS_DONE, "2026-05-19T09:35:00"));
        data.notes.add(new DailyNoteEntity("2026-05-19", "Good day", "2026-05-19T21:00:00"));
        return data;
    }

    @Test
    public void jsonRoundTripKeepsEveryField() throws Exception {
        BackupData original = sample();
        BackupData restored = BackupCodec.fromJson(BackupCodec.toJson(original));

        assertEquals(BackupCodec.SCHEMA_VERSION, restored.schemaVersion);
        assertEquals("2026-05-20T09:00:00", restored.exportedAt);
        assertEquals("dark", restored.settings.get("theme"));
        assertEquals("Sam", restored.settings.get("displayName"));

        assertEquals(1, restored.categories.size());
        CategoryEntity category = restored.categories.get(0);
        assertEquals(1, category.id);
        assertEquals("Home", category.name);
        assertEquals("#9671C8", category.color);
        assertEquals("home", category.icon);

        assertEquals(1, restored.tasks.size());
        TaskEntity task = restored.tasks.get(0);
        assertEquals(5, task.id);
        assertEquals("Read", task.title);
        assertEquals("A chapter", task.description);
        assertEquals(TaskEntity.TYPE_RECURRING, task.taskType);
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, task.status);
        assertEquals("DAYS:MONDAY,WEDNESDAY", task.repeatRule);
        assertTrue(task.reminderEnabled);
        assertEquals("09:30", task.reminderTime);
        assertEquals(TaskEntity.REMINDER_ALARM, task.reminderType);
        assertEquals("content://sounds/alarm", task.alarmSound);
        assertEquals("beep", task.notificationSound);
        assertEquals("2026-05-01", task.startDate);
        assertEquals("2026-06-01", task.dueDate);
        assertTrue(task.isFavorite);
        assertEquals("2026-05-01T08:00:00", task.createdAt);

        assertEquals(1, restored.completions.size());
        assertEquals(TaskEntity.STATUS_DONE, restored.completions.get(0).status);
        assertEquals(1, restored.notes.size());
        assertEquals("Good day", restored.notes.get(0).content);
    }

    @Test
    public void olderTasksWithoutAlarmColumnsGetSafeDefaults() throws Exception {
        String json = BackupCodec.toJson(sample());
        JSONObject root = new JSONObject(json);
        JSONObject task = root.getJSONArray("tasks").getJSONObject(0);
        task.remove("reminderType");
        task.remove("alarmSound");
        task.remove("notificationSound");

        BackupData restored = BackupCodec.fromJson(root.toString());
        TaskEntity result = restored.tasks.get(0);
        assertEquals(TaskEntity.REMINDER_NOTIFICATION, result.reminderType);
        assertEquals("", result.alarmSound);
        assertEquals("", result.notificationSound);
    }

    @Test
    public void newerSchemaIsRejected() throws Exception {
        JSONObject root = new JSONObject(BackupCodec.toJson(sample()));
        root.put("schemaVersion", BackupCodec.SCHEMA_VERSION + 1);
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(root.toString()));
        assertTrue(error.getMessage().contains("newer"));
    }

    @Test
    public void oldSchemaIsRejected() throws Exception {
        JSONObject root = new JSONObject(BackupCodec.toJson(sample()));
        root.put("schemaVersion", 0);
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(root.toString()));
        assertTrue(error.getMessage().contains("old"));
    }

    @Test
    public void corruptJsonIsRejected() {
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson("{ not json"));
        assertTrue(error.getMessage().contains("not a valid"));
    }

    @Test
    public void missingTableIsRejected() throws Exception {
        JSONObject root = new JSONObject(BackupCodec.toJson(sample()));
        root.remove("notes");
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(root.toString()));
        assertTrue(error.getMessage().contains("incomplete"));
    }

    @Test
    public void taskWithUnknownCategoryIsRejected() throws Exception {
        BackupData data = sample();
        data.tasks.get(0).categoryId = 99;
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(BackupCodec.toJson(data)));
        assertTrue(error.getMessage().contains("missing category"));
    }

    @Test
    public void duplicateCompletionForDayIsRejected() throws Exception {
        BackupData data = sample();
        data.completions.add(new TaskCompletionEntity(5, "2026-05-19",
                TaskEntity.STATUS_TODO, ""));
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(BackupCodec.toJson(data)));
        assertTrue(error.getMessage().contains("two completions"));
    }

    @Test
    public void dueBeforeStartIsRejected() throws Exception {
        BackupData data = sample();
        data.tasks.get(0).dueDate = "2026-04-01";
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(BackupCodec.toJson(data)));
        assertTrue(error.getMessage().contains("due before"));
    }

    @Test
    public void reminderWithoutTimeIsRejected() throws Exception {
        BackupData data = sample();
        data.tasks.get(0).reminderTime = "";
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(BackupCodec.toJson(data)));
        assertTrue(error.getMessage().contains("reminder time"));
    }

    @Test
    public void emptyNoteIsRejected() throws Exception {
        BackupData data = sample();
        data.notes.get(0).content = "   ";
        BackupException error = assertThrows(BackupException.class,
                () -> BackupCodec.fromJson(BackupCodec.toJson(data)));
        assertTrue(error.getMessage().contains("empty"));
    }

    @Test
    public void oneTimeTaskLosesStrayRepeatRule() throws Exception {
        BackupData data = sample();
        data.tasks.get(0).taskType = TaskEntity.TYPE_ONE_TIME;
        data.tasks.get(0).repeatRule = "DAILY";
        BackupData restored = BackupCodec.fromJson(BackupCodec.toJson(data));
        assertEquals("NONE", restored.tasks.get(0).repeatRule);
    }

    @Test
    public void readingTablesAndTaskLinkSurviveRoundTrip() throws Exception {
        BackupData data = sample();

        ReadingBookEntity book = new ReadingBookEntity();
        book.id = 11;
        book.title = "Deep Work";
        book.author = "Cal Newport";
        book.category = "Focus";
        book.totalPages = 300;
        book.startPage = 5;
        book.status = ReadingBookEntity.STATUS_READING;
        book.createdAt = "2026-05-01T08:00:00";
        book.updatedAt = "2026-05-19T08:00:00";
        data.readingBooks.add(book);

        ReadingSessionEntity session = new ReadingSessionEntity();
        session.id = 21;
        session.bookId = 11;
        session.date = "2026-05-19";
        session.startPage = 5;
        session.endPage = 30;
        session.pagesRead = 25;
        session.durationMinutes = 45;
        session.notes = "Focused morning";
        session.createdAt = "2026-05-19T09:00:00";
        data.readingSessions.add(session);

        ReadingNoteEntity note = new ReadingNoteEntity();
        note.id = 31;
        note.bookId = 11;
        note.pageNumber = 22;
        note.content = "Protect deep work blocks";
        note.createdAt = "2026-05-19T09:05:00";
        note.updatedAt = "2026-05-19T09:05:00";
        data.readingNotes.add(note);

        ReadingGoalEntity goal = new ReadingGoalEntity();
        goal.id = 41;
        goal.period = ReadingGoalEntity.PERIOD_WEEKLY;
        goal.targetPages = 150;
        goal.targetMinutes = 300;
        goal.updatedAt = "2026-05-19T09:00:00";
        data.readingGoals.add(goal);

        data.tasks.get(0).readingBookId = 11;

        BackupData restored = BackupCodec.fromJson(BackupCodec.toJson(data));

        assertEquals(1, restored.readingBooks.size());
        assertEquals("Deep Work", restored.readingBooks.get(0).title);
        assertEquals(11, restored.tasks.get(0).readingBookId);
        assertEquals(1, restored.readingSessions.size());
        assertEquals(25, restored.readingSessions.get(0).pagesRead);
        assertEquals("2026-05-19", restored.readingSessions.get(0).date);
        assertEquals(1, restored.readingNotes.size());
        assertEquals(22, restored.readingNotes.get(0).pageNumber);
        assertEquals(1, restored.readingGoals.size());
        assertEquals(150, restored.readingGoals.get(0).targetPages);
    }

    @Test
    public void oldBackupsWithoutReadingArraysStillRestore() throws Exception {
        JSONObject root = new JSONObject(BackupCodec.toJson(sample()));
        root.remove("readingBooks");
        root.remove("readingSessions");
        root.remove("readingNotes");
        root.remove("readingGoals");
        JSONObject task = root.getJSONArray("tasks").getJSONObject(0);
        task.remove("readingBookId");

        BackupData restored = BackupCodec.fromJson(root.toString());

        assertEquals(0, restored.readingBooks.size());
        assertEquals(0, restored.tasks.get(0).readingBookId);
    }
}

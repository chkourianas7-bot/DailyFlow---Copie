package com.dailyflow.app.data.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.framework.FrameworkSQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Executes the 4 -> 5 migration on the real version-4 schema under Robolectric, so the
 * data-preservation and constraint guarantees can be checked without a device.
 *
 * <p>The instrumentation {@code DatabaseMigrationTest} additionally runs Room's own
 * schema validation; this test proves the DDL itself executes and preserves rows.</p>
 */
@RunWith(RobolectricTestRunner.class)
public class TaskLifecycleMigrationTest {

    private static final String DB_NAME = "task-lifecycle-migration-jvm.db";

    private Context context;
    private SQLiteDatabase raw;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        raw = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null);
        raw.execSQL("CREATE TABLE IF NOT EXISTS categories ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "name TEXT NOT NULL, color TEXT NOT NULL, icon TEXT NOT NULL, "
                + "createdAt TEXT NOT NULL)");
        raw.execSQL("CREATE TABLE IF NOT EXISTS tasks ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "categoryId INTEGER NOT NULL, title TEXT NOT NULL, "
                + "description TEXT NOT NULL, taskType TEXT NOT NULL, status TEXT NOT NULL, "
                + "repeatRule TEXT NOT NULL, reminderEnabled INTEGER NOT NULL, "
                + "reminderTime TEXT, reminderType TEXT NOT NULL, alarmSound TEXT NOT NULL, "
                + "notificationSound TEXT NOT NULL, startDate TEXT NOT NULL, dueDate TEXT, "
                + "priority TEXT NOT NULL, pausedUntil TEXT, readingBookId INTEGER NOT NULL, "
                + "isFavorite INTEGER NOT NULL, isArchived INTEGER NOT NULL, "
                + "createdAt TEXT NOT NULL, "
                + "FOREIGN KEY(categoryId) REFERENCES categories(id) "
                + "ON UPDATE NO ACTION ON DELETE RESTRICT)");
        raw.execSQL("CREATE TABLE IF NOT EXISTS task_completions ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "taskId INTEGER NOT NULL, date TEXT NOT NULL, status TEXT NOT NULL, "
                + "completedAt TEXT NOT NULL, "
                + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        raw.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS "
                + "index_task_completions_taskId_date "
                + "ON task_completions(taskId, date)");
        raw.execSQL("CREATE TABLE IF NOT EXISTS reading_books ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, "
                + "author TEXT NOT NULL, category TEXT NOT NULL, coverUri TEXT NOT NULL, "
                + "totalPages INTEGER NOT NULL, startPage INTEGER NOT NULL, "
                + "status TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)");
    }

    @After
    public void tearDown() {
        if (raw != null) {
            raw.close();
        }
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void migration4To5PreservesRowsAndBackfillsOriginalDueDate() {
        raw.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-05-01T08:00:00')");
        raw.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "readingBookId, isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'Recurring', '', 'RECURRING', 'SKIPPED', 'DAILY', 1, '09:00', "
                + "'NOTIFICATION', '', '', '2026-05-01', '2026-05-20', 'HIGH', NULL, "
                + "0, 1, 0, '2026-05-01T08:00:00')");
        raw.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "readingBookId, isFavorite, isArchived, createdAt) VALUES "
                + "(2, 1, 'No deadline', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, "
                + "'NONE', '', '', '2026-05-01', NULL, 'NORMAL', NULL, "
                + "0, 0, 0, '2026-05-01T08:00:00')");
        raw.execSQL("INSERT INTO task_completions (taskId, date, status, completedAt) "
                + "VALUES (1, '2026-05-19', 'SKIPPED', '')");
        raw.execSQL("INSERT INTO task_completions (taskId, date, status, completedAt) "
                + "VALUES (1, '2026-05-20', 'DONE', '2026-05-20T10:00:00')");
        raw.execSQL("INSERT INTO reading_books (id, title, author, category, coverUri, "
                + "totalPages, startPage, status, createdAt, updatedAt) VALUES "
                + "(1, 'Deep Work', 'Cal Newport', 'Focus', '', 300, 0, 'READING', "
                + "'2026-05-01T08:00:00', '2026-05-01T08:00:00')");

        SupportSQLiteDatabase support = new FrameworkSQLiteDatabase(raw);
        support.execSQL("PRAGMA foreign_keys=ON");
        DatabaseMigrations.MIGRATION_4_5.migrate(support);

        assertEquals(2, count(support, "SELECT COUNT(*) FROM tasks"));
        assertEquals("SKIPPED", string(support, "SELECT status FROM tasks WHERE id = 1"));
        assertEquals("2026-05-20",
                string(support, "SELECT originalDueDate FROM tasks WHERE id = 1"));
        assertNull(string(support, "SELECT originalDueDate FROM tasks WHERE id = 2"));
        assertEquals(0, count(support,
                "SELECT estimatedMinutes FROM tasks WHERE id = 1"));
        assertEquals("", string(support, "SELECT project FROM tasks WHERE id = 1"));

        assertEquals(2, count(support, "SELECT COUNT(*) FROM task_completions"));
        assertEquals("SKIPPED", string(support,
                "SELECT status FROM task_completions WHERE date = '2026-05-19'"));
        assertEquals("DONE", string(support,
                "SELECT status FROM task_completions WHERE date = '2026-05-20'"));
        assertEquals("", string(support,
                "SELECT startedAt FROM task_completions WHERE date = '2026-05-20'"));
        assertEquals("", string(support,
                "SELECT nextAction FROM task_completions WHERE date = '2026-05-20'"));

        assertEquals(1, count(support, "SELECT COUNT(*) FROM reading_books"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_time_sessions"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_activity_events"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_notes"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_postponements"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_reminders"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM task_overdue_reviews"));
        assertEquals(0, count(support, "SELECT COUNT(*) FROM daily_reviews"));

        insertSession(support, 1, "2026-05-20", 1_000L, 0L, 0L, "RUNNING", 1, "AUTO");
        assertThrows(SQLiteConstraintException.class,
                () -> insertSession(support, 2, "2026-05-20", 2_000L, 0L, 0L,
                        "RUNNING", 1, "AUTO"));
        insertSession(support, 1, "2026-05-19", 1_000L, 2_000L, 1L, "CLOSED", null, "AUTO");
        insertSession(support, 2, "2026-05-19", 3_000L, 4_000L, 1L, "CLOSED", null, "AUTO");
        assertEquals(3, count(support, "SELECT COUNT(*) FROM task_time_sessions"));

        support.execSQL("DELETE FROM tasks WHERE id = 1");
        assertEquals(0, count(support,
                "SELECT COUNT(*) FROM task_time_sessions WHERE taskId = 1"));
        assertEquals(0, count(support,
                "SELECT COUNT(*) FROM task_completions WHERE taskId = 1"));
        assertEquals(1, count(support, "SELECT COUNT(*) FROM reading_books"));
    }

    @Test
    public void migration4To5KeepsOverdueReviewUniquePerOccurrence() {
        raw.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-05-01T08:00:00')");
        raw.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "readingBookId, isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'Overdue', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, "
                + "'NONE', '', '', '2026-05-01', '2026-05-20', 'NORMAL', NULL, "
                + "0, 0, 0, '2026-05-01T08:00:00')");

        SupportSQLiteDatabase support = new FrameworkSQLiteDatabase(raw);
        support.execSQL("PRAGMA foreign_keys=ON");
        DatabaseMigrations.MIGRATION_4_5.migrate(support);

        support.execSQL("INSERT INTO task_overdue_reviews (taskId, occurrenceDate, "
                + "promptedAt, reasonCode, explanation, action, decidedAt) VALUES "
                + "(1, '2026-05-20', '2026-05-21T08:00:00', '', '', 'KEEP_OVERDUE', "
                + "'2026-05-21T08:01:00')");
        assertEquals(1, count(support,
                "SELECT COUNT(*) FROM task_overdue_reviews WHERE taskId = 1"));
        assertThrows(SQLiteConstraintException.class,
                () -> support.execSQL("INSERT INTO task_overdue_reviews (taskId, "
                        + "occurrenceDate, promptedAt, reasonCode, explanation, action, "
                        + "decidedAt) VALUES (1, '2026-05-20', '', '', '', 'KEEP_OVERDUE', "
                        + "'')"));
    }

    private static void insertSession(SupportSQLiteDatabase database, long taskId,
                                      String date, long startedAt, long endedAt,
                                      long duration, String state, Integer activeSlot,
                                      String source) {
        database.execSQL("INSERT INTO task_time_sessions (taskId, occurrenceDate, "
                + "startedAtEpochMillis, endedAtEpochMillis, durationSeconds, state, "
                + "activeSlot, source, bootCount, correctedSessionId, "
                + "supersededBySessionId, note, createdAt) VALUES ("
                + taskId + ", '" + date + "', " + startedAt + ", " + endedAt + ", "
                + duration + ", '" + state + "', "
                + (activeSlot == null ? "NULL" : String.valueOf(activeSlot)) + ", '"
                + source + "', 1, 0, 0, '', '')");
    }

    private static int count(SupportSQLiteDatabase database, String sql) {
        try (Cursor cursor = database.query(sql)) {
            cursor.moveToFirst();
            return cursor.getInt(0);
        }
    }

    private static String string(SupportSQLiteDatabase database, String sql) {
        try (Cursor cursor = database.query(sql)) {
            cursor.moveToFirst();
            return cursor.isNull(0) ? null : cursor.getString(0);
        }
    }
}

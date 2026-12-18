package com.dailyflow.app.data.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Proves the version 1 -> 2 migration keeps existing rows and backfills reminder
 * types instead of wiping data.
 */
@RunWith(AndroidJUnit4.class)
public class DatabaseMigrationTest {

    private static final String TEST_DB = "migration-test.db";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class);

    @Test
    public void migration1To2KeepsRowsAndBackfillsReminderType() throws Exception {
        SupportSQLiteDatabase database = helper.createDatabase(TEST_DB, 1);
        database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-01-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, startDate, dueDate, "
                + "isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'With reminder', '', 'ONE_TIME', 'TODO', 'NONE', 1, '09:00', "
                + "'2026-01-01', NULL, 0, 0, '2026-01-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, startDate, dueDate, "
                + "isFavorite, isArchived, createdAt) VALUES "
                + "(2, 1, 'No reminder', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, "
                + "'2026-01-01', NULL, 0, 0, '2026-01-01T08:00:00')");
        database.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                TEST_DB, 2, true, DatabaseMigrations.MIGRATION_1_2);

        assertEquals(2, count(migrated, "SELECT COUNT(*) FROM tasks"));
        assertEquals("NOTIFICATION", string(migrated,
                "SELECT reminderType FROM tasks WHERE id = 1"));
        assertEquals("NONE", string(migrated,
                "SELECT reminderType FROM tasks WHERE id = 2"));
        assertEquals("", string(migrated,
                "SELECT alarmSound FROM tasks WHERE id = 1"));
        assertEquals("", string(migrated,
                "SELECT notificationSound FROM tasks WHERE id = 1"));
    }

    @Test
    public void migration2To3AddsPriorityPauseAndSubtasks() throws Exception {
        String db = "migration-2-3-test.db";
        SupportSQLiteDatabase database = helper.createDatabase(db, 2);
        database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-01-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, isFavorite, "
                + "isArchived, createdAt) VALUES "
                + "(1, 1, 'Keep me', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, 'NONE', "
                + "'', '', '2026-01-01', NULL, 0, 0, '2026-01-01T08:00:00')");
        database.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                db, 3, true, DatabaseMigrations.MIGRATION_2_3);

        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM tasks"));
        assertEquals("NORMAL", string(migrated,
                "SELECT priority FROM tasks WHERE id = 1"));
        assertEquals(null, string(migrated,
                "SELECT pausedUntil FROM tasks WHERE id = 1"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM subtasks"));
        migrated.execSQL("INSERT INTO subtasks (taskId, title, isDone, sortOrder) "
                + "VALUES (1, 'First step', 0, 0)");
        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM subtasks"));
    }

    @Test
    public void migration3To4AddsReadingTablesWithoutTouchingTasks() throws Exception {
        String db = "migration-3-4-test.db";
        SupportSQLiteDatabase database = helper.createDatabase(db, 3);
        database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-01-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'Keep me', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, 'NONE', "
                + "'', '', '2026-01-01', NULL, 'NORMAL', NULL, 0, 0, "
                + "'2026-01-01T08:00:00')");
        database.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                db, 4, true, DatabaseMigrations.MIGRATION_3_4);

        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM tasks"));
        assertEquals("Keep me", string(migrated,
                "SELECT title FROM tasks WHERE id = 1"));
        assertEquals(0, count(migrated,
                "SELECT readingBookId FROM tasks WHERE id = 1"));

        migrated.execSQL("INSERT INTO reading_books (id, title, author, category, "
                + "coverUri, totalPages, startPage, status, createdAt, updatedAt) VALUES "
                + "(1, 'Deep Work', 'Cal Newport', 'Focus', '', 300, 0, 'READING', "
                + "'2026-01-01T08:00:00', '2026-01-01T08:00:00')");
        migrated.execSQL("INSERT INTO reading_sessions (id, bookId, date, startPage, "
                + "endPage, pagesRead, durationMinutes, notes, createdAt) VALUES "
                + "(1, 1, '2026-01-02', 0, 20, 20, 30, '', '2026-01-02T09:00:00')");
        migrated.execSQL("INSERT INTO reading_notes (id, bookId, pageNumber, content, "
                + "createdAt, updatedAt) VALUES "
                + "(1, 1, 12, 'A note', '2026-01-02T09:10:00', '2026-01-02T09:10:00')");
        migrated.execSQL("INSERT INTO reading_goals (id, period, targetPages, "
                + "targetMinutes, updatedAt) VALUES "
                + "(1, 'DAILY', 20, 30, '2026-01-02T09:00:00')");

        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_books"));
        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_sessions"));
        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_notes"));
        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_goals"));

        migrated.execSQL("PRAGMA foreign_keys=ON");
        migrated.execSQL("DELETE FROM reading_books WHERE id = 1");
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM reading_sessions"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM reading_notes"));
    }

    @Test
    public void migration4To5KeepsDataAndBackfillsOriginalDueDate() throws Exception {
        String db = "migration-4-5-test.db";
        SupportSQLiteDatabase database = helper.createDatabase(db, 4);
        database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-05-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "readingBookId, isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'Recurring', '', 'RECURRING', 'SKIPPED', 'DAILY', 1, '09:00', "
                + "'NOTIFICATION', '', '', '2026-05-01', '2026-05-20', 'HIGH', NULL, "
                + "0, 1, 0, '2026-05-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, reminderType, "
                + "alarmSound, notificationSound, startDate, dueDate, priority, pausedUntil, "
                + "readingBookId, isFavorite, isArchived, createdAt) VALUES "
                + "(2, 1, 'No deadline', '', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, "
                + "'NONE', '', '', '2026-05-01', NULL, 'NORMAL', NULL, "
                + "0, 0, 0, '2026-05-01T08:00:00')");
        database.execSQL("INSERT INTO task_completions (taskId, date, status, completedAt) "
                + "VALUES (1, '2026-05-19', 'SKIPPED', '')");
        database.execSQL("INSERT INTO task_completions (taskId, date, status, completedAt) "
                + "VALUES (1, '2026-05-20', 'DONE', '2026-05-20T10:00:00')");
        database.execSQL("INSERT INTO reading_books (id, title, author, category, "
                + "coverUri, totalPages, startPage, status, createdAt, updatedAt) VALUES "
                + "(1, 'Deep Work', 'Cal Newport', 'Focus', '', 300, 0, 'READING', "
                + "'2026-05-01T08:00:00', '2026-05-01T08:00:00')");
        database.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                db, 5, true, DatabaseMigrations.MIGRATION_4_5);

        assertEquals(2, count(migrated, "SELECT COUNT(*) FROM tasks"));
        assertEquals("SKIPPED", string(migrated,
                "SELECT status FROM tasks WHERE id = 1"));
        assertEquals("2026-05-20", string(migrated,
                "SELECT originalDueDate FROM tasks WHERE id = 1"));
        assertEquals(null, string(migrated,
                "SELECT originalDueDate FROM tasks WHERE id = 2"));
        assertEquals(0, count(migrated,
                "SELECT estimatedMinutes FROM tasks WHERE id = 1"));
        assertEquals("", string(migrated,
                "SELECT project FROM tasks WHERE id = 1"));

        assertEquals(2, count(migrated, "SELECT COUNT(*) FROM task_completions"));
        assertEquals("SKIPPED", string(migrated,
                "SELECT status FROM task_completions WHERE date = '2026-05-19'"));
        assertEquals("DONE", string(migrated,
                "SELECT status FROM task_completions WHERE date = '2026-05-20'"));
        assertEquals("", string(migrated,
                "SELECT startedAt FROM task_completions WHERE date = '2026-05-20'"));
        assertEquals("", string(migrated,
                "SELECT nextAction FROM task_completions WHERE date = '2026-05-20'"));
        assertEquals(0, count(migrated,
                "SELECT estimatedMinutes FROM task_completions WHERE date = '2026-05-20'"));

        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_books"));

        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_time_sessions"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_activity_events"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_notes"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_postponements"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_reminders"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_overdue_reviews"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM daily_reviews"));

        migrated.execSQL("PRAGMA foreign_keys=ON");
        migrated.execSQL("INSERT INTO task_time_sessions (taskId, occurrenceDate, "
                + "startedAtEpochMillis, endedAtEpochMillis, durationSeconds, state, "
                + "activeSlot, source, bootCount, correctedSessionId, "
                + "supersededBySessionId, note, createdAt) VALUES "
                + "(1, '2026-05-20', 1000, 0, 0, 'RUNNING', 1, 'AUTO', 1, 0, 0, '', '')");
        assertThrows(SQLiteConstraintException.class, () -> migrated.execSQL(
                "INSERT INTO task_time_sessions (taskId, occurrenceDate, "
                        + "startedAtEpochMillis, endedAtEpochMillis, durationSeconds, state, "
                        + "activeSlot, source, bootCount, correctedSessionId, "
                        + "supersededBySessionId, note, createdAt) VALUES "
                        + "(2, '2026-05-20', 2000, 0, 0, 'RUNNING', 1, 'AUTO', 1, 0, 0, '', '')"));
        migrated.execSQL("INSERT INTO task_time_sessions (taskId, occurrenceDate, "
                + "startedAtEpochMillis, endedAtEpochMillis, durationSeconds, state, "
                + "activeSlot, source, bootCount, correctedSessionId, "
                + "supersededBySessionId, note, createdAt) VALUES "
                + "(1, '2026-05-19', 1000, 2000, 1, 'CLOSED', NULL, 'AUTO', 1, 0, 0, '', '')");
        migrated.execSQL("INSERT INTO task_time_sessions (taskId, occurrenceDate, "
                + "startedAtEpochMillis, endedAtEpochMillis, durationSeconds, state, "
                + "activeSlot, source, bootCount, correctedSessionId, "
                + "supersededBySessionId, note, createdAt) VALUES "
                + "(2, '2026-05-19', 3000, 4000, 1, 'CLOSED', NULL, 'AUTO', 1, 0, 0, '', '')");
        assertEquals(3, count(migrated, "SELECT COUNT(*) FROM task_time_sessions"));

        migrated.execSQL("DELETE FROM tasks WHERE id = 1");
        assertEquals(0, count(migrated,
                "SELECT COUNT(*) FROM task_time_sessions WHERE taskId = 1"));
        assertEquals(0, count(migrated,
                "SELECT COUNT(*) FROM task_completions WHERE taskId = 1"));
        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM reading_books"));
    }

    @Test
    public void migration1To5FullChainKeepsData() throws Exception {
        String db = "migration-1-5-test.db";
        SupportSQLiteDatabase database = helper.createDatabase(db, 1);
        database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
                + "VALUES (1, 'Home', '#258B55', 'home', '2026-01-01T08:00:00')");
        database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
                + "status, repeatRule, reminderEnabled, reminderTime, startDate, dueDate, "
                + "isFavorite, isArchived, createdAt) VALUES "
                + "(1, 1, 'Keep me', '', 'RECURRING', 'TODO', 'DAILY', 1, '09:00', "
                + "'2026-06-01', '2026-06-05', 0, 0, '2026-06-01T08:00:00')");
        database.close();

        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
                db, 5, true, DatabaseMigrations.ALL);

        assertEquals(1, count(migrated, "SELECT COUNT(*) FROM tasks"));
        assertEquals("Keep me", string(migrated,
                "SELECT title FROM tasks WHERE id = 1"));
        assertEquals("NOTIFICATION", string(migrated,
                "SELECT reminderType FROM tasks WHERE id = 1"));
        assertEquals("NORMAL", string(migrated,
                "SELECT priority FROM tasks WHERE id = 1"));
        assertEquals(0, count(migrated,
                "SELECT readingBookId FROM tasks WHERE id = 1"));
        assertEquals("2026-06-05", string(migrated,
                "SELECT originalDueDate FROM tasks WHERE id = 1"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_completions"));
        assertEquals(0, count(migrated, "SELECT COUNT(*) FROM task_time_sessions"));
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
            return cursor.getString(0);
        }
    }
}

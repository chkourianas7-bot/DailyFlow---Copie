package com.dailyflow.app.data.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.sqlite.db.framework.FrameworkSQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/** Executes the 5 -> 6 migration on a version-5 tasks table, proving that
 *  {@code task_groups} is created, {@code group_id} is added to tasks, and pre-existing
 *  tasks (with completions and reminders) are preserved with group_id = null. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskGroupMigrationTest {

    private static final String DB_NAME = "task-group-migration-jvm.db";

    private Context context;
    private SQLiteDatabase raw;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        raw = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null);
        createV5Schema(raw);
        insertV5Task(raw);
    }

    @After
    public void tearDown() {
        raw.close();
        context.deleteDatabase(DB_NAME);
    }

    private static void createV5Schema(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS categories ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "name TEXT NOT NULL, color TEXT NOT NULL, icon TEXT NOT NULL, "
                + "createdAt TEXT NOT NULL)");
        db.execSQL("INSERT INTO categories VALUES (1, 'Work', '#258B55', 'work', "
                + "'2026-01-01T00:00:00')");

        db.execSQL("CREATE TABLE IF NOT EXISTS tasks ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "categoryId INTEGER NOT NULL, title TEXT NOT NULL, "
                + "description TEXT NOT NULL, taskType TEXT NOT NULL, status TEXT NOT NULL, "
                + "repeatRule TEXT NOT NULL, reminderEnabled INTEGER NOT NULL, "
                + "reminderTime TEXT, reminderType TEXT NOT NULL, alarmSound TEXT NOT NULL, "
                + "notificationSound TEXT NOT NULL, startDate TEXT NOT NULL, dueDate TEXT, "
                + "priority TEXT NOT NULL, pausedUntil TEXT, readingBookId INTEGER NOT NULL, "
                + "originalDueDate TEXT, estimatedMinutes INTEGER NOT NULL, project TEXT NOT NULL, "
                + "isFavorite INTEGER NOT NULL, isArchived INTEGER NOT NULL, "
                + "createdAt TEXT NOT NULL, "
                + "FOREIGN KEY(categoryId) REFERENCES categories(id) "
                + "ON UPDATE NO ACTION ON DELETE RESTRICT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS task_completions ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "taskId INTEGER NOT NULL, date TEXT NOT NULL, status TEXT NOT NULL, "
                + "completedAt TEXT NOT NULL, "
                + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE TABLE IF NOT EXISTS task_reminders ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "taskId INTEGER NOT NULL, occurrenceDate TEXT NOT NULL, "
                + "triggerAtEpochMillis INTEGER NOT NULL, reminderType TEXT NOT NULL, "
                + "status TEXT NOT NULL, source TEXT NOT NULL, reasonCode TEXT NOT NULL, "
                + "createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL, "
                + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
    }

    private static void insertV5Task(SQLiteDatabase db) {
        db.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, status, "
                + "repeatRule, reminderEnabled, reminderTime, reminderType, alarmSound, "
                + "notificationSound, startDate, dueDate, priority, pausedUntil, readingBookId, "
                + "originalDueDate, estimatedMinutes, project, isFavorite, isArchived, createdAt) "
                + "VALUES (42, 1, 'Existing task', 'kept', 'ONE_TIME', 'TODO', 'NONE', 0, NULL, "
                + "'NONE', '', '', '2026-01-01', NULL, 'NORMAL', NULL, 0, NULL, 0, 'DailyFlow', "
                + "0, 0, '2026-01-01T00:00:00')");
        db.execSQL("INSERT INTO task_completions (taskId, date, status, completedAt) "
                + "VALUES (42, '2026-05-19', 'DONE', '2026-05-19T09:00:00')");
        db.execSQL("INSERT INTO task_reminders (taskId, occurrenceDate, triggerAtEpochMillis, "
                + "reminderType, status, source, reasonCode, createdAt, updatedAt) "
                + "VALUES (42, '2026-05-20', 1747700000000, 'NOTIFICATION', 'DUE', 'system', "
                + "'scheduled', '2026-05-20T08:00:00', '2026-05-20T08:00:00')");
    }

    private static List<String> columnNames(SQLiteDatabase db, String table) {
        Cursor cursor = null;
        try {
            cursor = db.query(table, new String[0], null, null, null, null, null);
            List<String> names = new ArrayList<>();
            for (int i = 0; i < cursor.getColumnCount(); i++) {
                names.add(cursor.getColumnName(i));
            }
            return names;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private static boolean tableExists(SQLiteDatabase db, String table) {
        Cursor cursor = db.query("sqlite_master", new String[]{"name"},
                "type = 'table' AND name = ?", new String[]{table}, null, null, null);
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    private static long countRows(SQLiteDatabase db, String table) {
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null);
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    @Test
    public void migrationAddsGroupTableAndGroupIdWithoutTouchingExistingData() {
        DatabaseMigrations.MIGRATION_5_6.migrate(
                new FrameworkSQLiteDatabase(raw));

        assertTrue(tableExists(raw, "task_groups"));
        assertTrue(columnNames(raw, "tasks").contains("group_id"));

        Cursor cursor = raw.query("tasks", new String[]{"id", "group_id"},
                "id = ?", new String[]{"42"}, null, null, null);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(42L, cursor.getLong(cursor.getColumnIndexOrThrow("id")));
            int groupIdColumn = cursor.getColumnIndexOrThrow("group_id");
            assertTrue("Pre-migration tasks must be unrouted (group_id = null)",
                    cursor.isNull(groupIdColumn));
        } finally {
            cursor.close();
        }

        assertEquals(1L, countRows(raw, "tasks"));
        assertEquals(1L, countRows(raw, "task_completions"));
        assertEquals(1L, countRows(raw, "task_reminders"));
        assertEquals(0L, countRows(raw, "task_groups"));
    }
}

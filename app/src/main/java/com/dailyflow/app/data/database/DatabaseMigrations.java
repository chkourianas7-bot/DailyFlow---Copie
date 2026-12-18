package com.dailyflow.app.data.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Room migration entry point. Destructive migrations are intentionally not enabled:
 * user data must survive every upgrade.
 */
public final class DatabaseMigrations {

    /** Adds reminder types and per-task sounds; existing reminders become notifications. */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE tasks ADD COLUMN reminderType TEXT NOT NULL DEFAULT 'NONE'");
            database.execSQL("ALTER TABLE tasks ADD COLUMN alarmSound TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE tasks ADD COLUMN notificationSound TEXT NOT NULL DEFAULT ''");
            database.execSQL("UPDATE tasks SET reminderType = "
                    + "CASE WHEN reminderEnabled = 1 THEN 'NOTIFICATION' ELSE 'NONE' END");
        }
    };

    /** Adds priority, temporary pauses and the subtask checklist table. */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL(
                    "ALTER TABLE tasks ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'");
            database.execSQL("ALTER TABLE tasks ADD COLUMN pausedUntil TEXT");
            database.execSQL("CREATE TABLE IF NOT EXISTS subtasks ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "title TEXT NOT NULL, "
                    + "isDone INTEGER NOT NULL, "
                    + "sortOrder INTEGER NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_subtasks_taskId ON subtasks(taskId)");
        }
    };

    /**
     * Adds the reading tracker tables and an optional book link on tasks. Existing
     * tasks keep readingBookId = 0, so nothing about the old data changes.
     */
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE tasks ADD COLUMN readingBookId INTEGER NOT NULL DEFAULT 0");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_readingBookId "
                    + "ON tasks(readingBookId)");

            database.execSQL("CREATE TABLE IF NOT EXISTS reading_books ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "title TEXT NOT NULL, "
                    + "author TEXT NOT NULL, "
                    + "category TEXT NOT NULL, "
                    + "coverUri TEXT NOT NULL, "
                    + "totalPages INTEGER NOT NULL, "
                    + "startPage INTEGER NOT NULL, "
                    + "status TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "updatedAt TEXT NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_books_status "
                    + "ON reading_books(status)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_books_title "
                    + "ON reading_books(title)");

            database.execSQL("CREATE TABLE IF NOT EXISTS reading_sessions ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "bookId INTEGER NOT NULL, "
                    + "date TEXT NOT NULL, "
                    + "startPage INTEGER NOT NULL, "
                    + "endPage INTEGER NOT NULL, "
                    + "pagesRead INTEGER NOT NULL, "
                    + "durationMinutes INTEGER NOT NULL, "
                    + "notes TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "FOREIGN KEY(bookId) REFERENCES reading_books(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_sessions_bookId "
                    + "ON reading_sessions(bookId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_sessions_date "
                    + "ON reading_sessions(date)");

            database.execSQL("CREATE TABLE IF NOT EXISTS reading_notes ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "bookId INTEGER NOT NULL, "
                    + "pageNumber INTEGER NOT NULL, "
                    + "content TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "updatedAt TEXT NOT NULL, "
                    + "FOREIGN KEY(bookId) REFERENCES reading_books(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_notes_bookId "
                    + "ON reading_notes(bookId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reading_notes_pageNumber "
                    + "ON reading_notes(pageNumber)");

            database.execSQL("CREATE TABLE IF NOT EXISTS reading_goals ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "period TEXT NOT NULL, "
                    + "targetPages INTEGER NOT NULL, "
                    + "targetMinutes INTEGER NOT NULL, "
                    + "updatedAt TEXT NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_reading_goals_period "
                    + "ON reading_goals(period)");
        }
    };

    /**
     * Adds the task lifecycle, time tracking, notes, postponements, reminder audit,
     * overdue review and daily review tables. Existing tasks, completions, reading data
     * and settings are preserved; {@code originalDueDate} is backfilled from the current
     * due date and never overwritten afterwards.
     */
    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE tasks ADD COLUMN estimatedMinutes INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE tasks ADD COLUMN project TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE tasks ADD COLUMN originalDueDate TEXT");
            database.execSQL("UPDATE tasks SET originalDueDate = dueDate "
                    + "WHERE dueDate IS NOT NULL");

            database.execSQL("ALTER TABLE task_completions ADD COLUMN startedAt TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN pausedAt TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN cancelledAt TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN reopenedAt TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN overduePromptedAt TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN estimatedMinutes INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE task_completions ADD COLUMN nextAction TEXT NOT NULL DEFAULT ''");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_time_sessions ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "startedAtEpochMillis INTEGER NOT NULL, "
                    + "endedAtEpochMillis INTEGER NOT NULL, "
                    + "durationSeconds INTEGER NOT NULL, "
                    + "state TEXT NOT NULL, "
                    + "activeSlot INTEGER, "
                    + "source TEXT NOT NULL, "
                    + "bootCount INTEGER NOT NULL, "
                    + "correctedSessionId INTEGER NOT NULL, "
                    + "supersededBySessionId INTEGER NOT NULL, "
                    + "note TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_time_sessions_taskId "
                    + "ON task_time_sessions(taskId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_time_sessions_occurrenceDate "
                    + "ON task_time_sessions(occurrenceDate)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_time_sessions_startedAtEpochMillis "
                    + "ON task_time_sessions(startedAtEpochMillis)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_time_sessions_state "
                    + "ON task_time_sessions(state)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_task_time_sessions_activeSlot "
                    + "ON task_time_sessions(activeSlot)");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_activity_events ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "type TEXT NOT NULL, "
                    + "fromStatus TEXT NOT NULL, "
                    + "toStatus TEXT NOT NULL, "
                    + "reasonCode TEXT NOT NULL, "
                    + "reasonText TEXT NOT NULL, "
                    + "sessionId INTEGER NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_activity_events_taskId "
                    + "ON task_activity_events(taskId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_activity_events_occurrenceDate "
                    + "ON task_activity_events(occurrenceDate)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_activity_events_createdAt "
                    + "ON task_activity_events(createdAt)");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_notes ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "type TEXT NOT NULL, "
                    + "content TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "updatedAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_notes_taskId "
                    + "ON task_notes(taskId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_notes_occurrenceDate "
                    + "ON task_notes(occurrenceDate)");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_postponements ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "kind TEXT NOT NULL, "
                    + "fromAt TEXT NOT NULL, "
                    + "toAt TEXT NOT NULL, "
                    + "reasonCode TEXT NOT NULL, "
                    + "reasonText TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_postponements_taskId "
                    + "ON task_postponements(taskId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_postponements_occurrenceDate "
                    + "ON task_postponements(occurrenceDate)");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_reminders ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "triggerAtEpochMillis INTEGER NOT NULL, "
                    + "reminderType TEXT NOT NULL, "
                    + "status TEXT NOT NULL, "
                    + "source TEXT NOT NULL, "
                    + "reasonCode TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "updatedAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_reminders_taskId "
                    + "ON task_reminders(taskId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_reminders_occurrenceDate "
                    + "ON task_reminders(occurrenceDate)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_reminders_triggerAtEpochMillis "
                    + "ON task_reminders(triggerAtEpochMillis)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_task_reminders_status "
                    + "ON task_reminders(status)");

            database.execSQL("CREATE TABLE IF NOT EXISTS task_overdue_reviews ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "taskId INTEGER NOT NULL, "
                    + "occurrenceDate TEXT NOT NULL, "
                    + "promptedAt TEXT NOT NULL, "
                    + "reasonCode TEXT NOT NULL, "
                    + "explanation TEXT NOT NULL, "
                    + "action TEXT NOT NULL, "
                    + "decidedAt TEXT NOT NULL, "
                    + "FOREIGN KEY(taskId) REFERENCES tasks(id) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS "
                    + "index_task_overdue_reviews_taskId_occurrenceDate "
                    + "ON task_overdue_reviews(taskId, occurrenceDate)");

            database.execSQL("CREATE TABLE IF NOT EXISTS daily_reviews ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "date TEXT NOT NULL, "
                    + "completedCount INTEGER NOT NULL, "
                    + "inProgressCount INTEGER NOT NULL, "
                    + "postponedCount INTEGER NOT NULL, "
                    + "trackedSeconds INTEGER NOT NULL, "
                    + "achievements TEXT NOT NULL, "
                    + "unfinishedPriorities TEXT NOT NULL, "
                    + "answerOne TEXT NOT NULL, "
                    + "answerTwo TEXT NOT NULL, "
                    + "answerThree TEXT NOT NULL, "
                    + "createdAt TEXT NOT NULL, "
                    + "updatedAt TEXT NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_reviews_date "
                    + "ON daily_reviews(date)");
        }
    };

    /**
     * Adds task groups and the optional {@code group_id} relationship on tasks. Routed tasks
     * keep their category, completion history and reminders, but are excluded from Today,
     * Tasks, daily goals, completion progress and normal task counts; they live only inside
     * their group. Existing tasks get group_id = null (unrouted), so nothing about old data
     * changes.
     */
    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS task_groups ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "name TEXT NOT NULL, "
                    + "color TEXT NOT NULL DEFAULT '#2F6B4F', "
                    + "icon TEXT NOT NULL DEFAULT 'group', "
                    + "position INTEGER NOT NULL DEFAULT 0, "
                    + "created_at TEXT NOT NULL)");

            database.execSQL("ALTER TABLE tasks ADD COLUMN group_id INTEGER");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_group_id "
                    + "ON tasks(group_id)");
        }
    };

    public static final Migration[] ALL =
            new Migration[]{MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6};

    private DatabaseMigrations() {
    }
}

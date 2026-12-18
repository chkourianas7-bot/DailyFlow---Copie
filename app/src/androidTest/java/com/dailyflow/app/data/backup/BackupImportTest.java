package com.dailyflow.app.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class BackupImportTest {

    private AppDatabase database;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void tearDown() {
        database.close();
    }

    private CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "home",
                "2026-05-01T08:00:00");
        category.id = id;
        return category;
    }

    private TaskEntity task(long id, long categoryId, String title) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = categoryId;
        task.title = title;
        task.startDate = "2026-05-01";
        task.createdAt = "2026-05-01T08:00:00";
        return task;
    }

    @Test
    public void validBackupReplacesEverything() {
        database.categoryDao().insert(category(1, "Old"));
        database.taskDao().insert(task(1, 1, "Old task"));

        BackupData data = new BackupData();
        data.categories.add(category(10, "New"));
        data.tasks.add(task(20, 10, "New task"));
        data.tasks.get(0).reminderType = TaskEntity.REMINDER_ALARM;
        data.tasks.get(0).reminderEnabled = true;
        data.tasks.get(0).reminderTime = "08:00";
        data.completions.add(new TaskCompletionEntity(20, "2026-05-10",
                TaskEntity.STATUS_DONE, "2026-05-10T08:05:00"));
        data.notes.add(new DailyNoteEntity("2026-05-10", "Imported", "2026-05-10T20:00:00"));

        BackupRepository.applyToDatabase(database, data);

        assertEquals(1, database.categoryDao().countSync());
        assertEquals(1, database.taskDao().countAllSync());
        assertEquals(1, database.completionDao().countSync());
        assertEquals(1, database.noteDao().countSync());
        TaskEntity stored = database.taskDao().getByIdSync(20);
        assertEquals("New task", stored.title);
        assertEquals(TaskEntity.REMINDER_ALARM, stored.reminderType);
    }

    @Test
    public void failedImportLeavesOldDataUntouched() {
        database.categoryDao().insert(category(1, "Old"));
        database.taskDao().insert(task(1, 1, "Old task"));
        database.noteDao().upsert(new DailyNoteEntity("2026-05-01", "Keep me",
                "2026-05-01T08:00:00"));

        BackupData broken = new BackupData();
        broken.categories.add(category(10, "New"));
        broken.tasks.add(task(20, 99, "Broken")); // category 99 does not exist

        assertThrows(SQLiteConstraintException.class,
                () -> BackupRepository.applyToDatabase(database, broken));

        assertEquals(1, database.categoryDao().countSync());
        assertEquals("Old", database.categoryDao().getByIdSync(1).name);
        assertEquals(1, database.taskDao().countAllSync());
        assertEquals("Old task", database.taskDao().getByIdSync(1).title);
        assertEquals(1, database.noteDao().countSync());
        assertEquals("Keep me", database.noteDao().getByDateSync("2026-05-01").content);
    }
}

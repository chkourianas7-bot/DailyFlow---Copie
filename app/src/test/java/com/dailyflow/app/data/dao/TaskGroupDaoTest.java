package com.dailyflow.app.data.dao;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.database.DatabaseMigrations;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** Covers task group routing semantics: routed tasks are excluded from normal queries. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskGroupDaoTest {

    private AppDatabase database;
    private long categoryId;
    private long groupId;

    @Before
    public void setUp() {
        database = Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase.class)
                .addMigrations(DatabaseMigrations.ALL)
                .build();
        categoryId = database.categoryDao().insert(new CategoryEntity(
                "Work", "#2F6B4F", "work", "2026-01-01T00:00:00"));
        groupId = database.taskGroupDao().insert(new TaskGroupEntity(
                "Launch", "#2F6B4F", "group", 0, "2026-01-01T00:00:00"));
    }

    @After
    public void tearDown() {
        database.close();
    }

    private TaskEntity normalTask(long id, String title) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = categoryId;
        task.title = title;
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.status = TaskEntity.STATUS_TODO;
        task.repeatRule = "NONE";
        task.startDate = "2026-01-01";
        task.createdAt = "2026-01-01T00:00:00";
        return task;
    }

    private TaskEntity routedTask(long id, String title, long group) {
        TaskEntity task = normalTask(id, title);
        task.groupId = group;
        return task;
    }

    @Test
    public void activeQueriesExcludeRoutedTasks() {
        database.taskDao().insert(normalTask(1, "Normal one"));
        database.taskDao().insert(routedTask(2, "Routed one", groupId));

        List<TaskEntity> active = database.taskDao().getActiveSync();
        assertEquals(1, active.size());
        assertEquals(1L, active.get(0).id);

        assertEquals(1, database.taskDao().countActiveSync());
        assertNotNull(database.taskDao().observeActive());

        List<TaskEntity> routed = database.taskDao()
                .getRoutedTasksForGroupSync(groupId);
        assertEquals(1, routed.size());
        assertEquals(2L, routed.get(0).id);
    }

    @Test
    public void routeAndUnrouteMoveTaskBetweenLists() {
        database.taskDao().insert(routedTask(3, "Routed", groupId));

        assertEquals(0, database.taskDao().countActiveSync());
        assertEquals(1, database.taskGroupDao().countTasksInGroup(groupId));

        database.taskDao().setGroup(3, null);

        assertEquals(1, database.taskDao().countActiveSync());
        assertEquals(0, database.taskGroupDao().countTasksInGroup(groupId));

        database.taskDao().setGroup(3, groupId);

        assertEquals(0, database.taskDao().countActiveSync());
        assertEquals(1, database.taskGroupDao().countTasksInGroup(groupId));
    }

    @Test
    public void groupCountsTrackMembership() {
        database.taskDao().insert(routedTask(5, "A", groupId));
        database.taskDao().insert(routedTask(6, "B", groupId));

        assertEquals(2, database.taskGroupDao().countTasksInGroup(groupId));

        database.taskDao().setGroup(6, null);

        assertEquals(1, database.taskGroupDao().countTasksInGroup(groupId));
        assertEquals(1, database.taskDao().countActiveSync());
    }
}

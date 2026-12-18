package com.dailyflow.app.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskGroupBackupCodecTest {

    private BackupData sample() {
        BackupData data = new BackupData();
        data.exportedAt = "2026-05-20T09:00:00";

        CategoryEntity category = new CategoryEntity("Home", "#9671C8", "home",
                "2026-05-01T08:00:00");
        category.id = 1;
        data.categories.add(category);

        TaskGroupEntity group = new TaskGroupEntity("Launch", "#2F6B4F", "group", 0,
                "2026-05-01T08:00:00");
        group.id = 7;
        data.taskGroups.add(group);

        TaskEntity routed = new TaskEntity();
        routed.id = 5;
        routed.categoryId = 1;
        routed.title = "Routed task";
        routed.groupId = 7L;
        routed.taskType = TaskEntity.TYPE_RECURRING;
        routed.repeatRule = "DAILY";
        routed.status = TaskEntity.STATUS_TODO;
        routed.startDate = "2026-05-01";
        routed.createdAt = "2026-05-01T08:00:00";
        data.tasks.add(routed);

        TaskEntity normal = new TaskEntity();
        normal.id = 6;
        normal.categoryId = 1;
        normal.title = "Normal task";
        normal.groupId = null;
        normal.taskType = TaskEntity.TYPE_ONE_TIME;
        normal.repeatRule = "NONE";
        normal.status = TaskEntity.STATUS_TODO;
        normal.startDate = "2026-05-01";
        normal.createdAt = "2026-05-01T08:00:00";
        data.tasks.add(normal);
        return data;
    }

    @Test
    public void jsonRoundTripKeepsGroupsAndGroupId() throws Exception {
        BackupData original = sample();
        String json = BackupCodec.toJson(original);

        // The serialized JSON must carry the group and the groupId link.
        JSONObject root = new JSONObject(json);
        assertNotNull(root.optJSONArray("taskGroups"));
        assertEquals(1, root.optJSONArray("taskGroups").length());
        JSONObject groupJson = root.optJSONArray("taskGroups").optJSONObject(0);
        assertEquals(7L, groupJson.optLong("id"));
        assertEquals("Launch", groupJson.optString("name"));
        assertEquals("#2F6B4F", groupJson.optString("color"));

        boolean foundGrouped = false;
        boolean foundNormal = false;
        for (int i = 0; i < root.optJSONArray("tasks").length(); i++) {
            JSONObject taskJson = root.optJSONArray("tasks").optJSONObject(i);
            if (taskJson.optLong("id") == 5) {
                foundGrouped = true;
                assertEquals(7L, taskJson.optLong("groupId"));
            }
            if (taskJson.optLong("id") == 6) {
                foundNormal = true;
                assertEquals(0, taskJson.optLong("groupId"));
            }
        }
        assertTrue("Routed task must carry groupId", foundGrouped);
        assertTrue("Normal task must carry groupId = 0", foundNormal);

        BackupData restored = BackupCodec.fromJson(json);

        assertEquals(1, restored.taskGroups.size());
        TaskGroupEntity restoredGroup = restored.taskGroups.get(0);
        assertEquals(7L, restoredGroup.id);
        assertEquals("Launch", restoredGroup.name);
        assertEquals("#2F6B4F", restoredGroup.color);
        assertEquals("group", restoredGroup.icon);
        assertEquals(0, restoredGroup.position);

        assertEquals(2, restored.tasks.size());
        TaskEntity restoredRouted = null;
        TaskEntity restoredNormal = null;
        for (TaskEntity task : restored.tasks) {
            if (task.id == 5) {
                restoredRouted = task;
            }
            if (task.id == 6) {
                restoredNormal = task;
            }
        }
        assertNotNull(restoredRouted);
        assertEquals(7L, (long) restoredRouted.groupId);
        assertEquals("Routed task", restoredRouted.title);
        assertNotNull(restoredNormal);
        assertNull("Normal task must restore unrouted", restoredNormal.groupId);
        assertEquals("Normal task", restoredNormal.title);
    }

    @Test
    public void restoreRejectsTaskReferencingMissingGroup() throws Exception {
        BackupData data = sample();
        // Point the routed task at a group id that does not exist in the backup.
        for (TaskEntity task : data.tasks) {
            if (task.title.equals("Routed task")) {
                task.groupId = 999L;
            }
        }
        String json = BackupCodec.toJson(data);

        try {
            BackupCodec.fromJson(json);
            throw new AssertionError("Expected BackupException for missing group");
        } catch (BackupException expected) {
            assertTrue(expected.getMessage().contains("missing group"));
        }
    }

    @Test
    public void oldBackupWithoutGroupsRestoresTasksUnrouted() throws Exception {
        BackupData data = new BackupData();
        data.exportedAt = "2026-05-20T09:00:00";

        CategoryEntity category = new CategoryEntity("Home", "#9671C8", "home",
                "2026-05-01T08:00:00");
        category.id = 1;
        data.categories.add(category);

        TaskEntity task = new TaskEntity();
        task.id = 5;
        task.categoryId = 1;
        task.title = "Old task";
        task.groupId = null;
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = "NONE";
        task.status = TaskEntity.STATUS_TODO;
        task.startDate = "2026-05-01";
        task.createdAt = "2026-05-01T08:00:00";
        data.tasks.add(task);

        // toJson writes groupId = 0 for unrouted tasks and an empty taskGroups array,
        // which fromJson accepts (no taskGroups key is also fine because optJSONArray
        // returns null and is skipped).
        BackupData restored = BackupCodec.fromJson(BackupCodec.toJson(data));
        assertTrue(restored.taskGroups.isEmpty());
        assertEquals(1, restored.tasks.size());
        assertNull("Unrouted task must restore with groupId = null",
                restored.tasks.get(0).groupId);
    }
}

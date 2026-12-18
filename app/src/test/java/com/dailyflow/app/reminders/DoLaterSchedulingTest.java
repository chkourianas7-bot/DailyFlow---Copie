package com.dailyflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.BootCountProvider;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.ui.reminders.StopReminderBottomSheet;
import com.dailyflow.app.ui.reminders.TaskQuickActionActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * Proves Do Later writes durable postponements/reminders, that one-off reminders are
 * re-enqueued after a reschedule pass, and that dismissing a reminder never changes the
 * task's lifecycle status.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class DoLaterSchedulingTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final int BOOT_COUNT = 7;

    private Context context;
    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private TaskEntity task;

    @Before
    public void setUp() throws Exception {
        context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        Constructor<TaskLifecycleRepository> constructor =
                TaskLifecycleRepository.class.getDeclaredConstructor(
                        Context.class, AppDatabase.class, BootCountProvider.class);
        constructor.setAccessible(true);
        repository = constructor.newInstance(context, db,
                (BootCountProvider) () -> BOOT_COUNT);

        long categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        task = new TaskEntity();
        task.categoryId = categoryId;
        task.title = "Draft the outline";
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = "NONE";
        task.startDate = DATE.toString();
        task.dueDate = "2026-05-25";
        task.originalDueDate = "2026-05-25";
        task.reminderEnabled = true;
        task.reminderTime = "09:00";
        task.reminderType = TaskEntity.REMINDER_NOTIFICATION;
        task.status = TaskEntity.STATUS_TODO;
        task.createdAt = "2026-05-01T08:00:00";
        task.id = db.taskDao().insert(task);
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void doLaterWritesPostponementAndKeepsDeadline() throws Exception {
        assertTrue(doLater(LocalDateTime.of(2026, 5, 20, 18, 0)).isSuccess());

        assertEquals("2026-05-25", db.taskDao().getByIdSync(task.id).dueDate);
        assertEquals("2026-05-25", db.taskDao().getByIdSync(task.id).originalDueDate);
        assertEquals(1, db.taskPostponementDao().countForTask(task.id));
        assertEquals(1, db.taskReminderDao().countScheduledForTask(task.id));

        TaskReminderEntity reminder = db.taskReminderDao().getForTaskSync(task.id).get(0);
        assertEquals(TaskReminderEntity.SOURCE_DO_LATER, reminder.source);
        assertEquals(TaskPostponementEntity.KIND_REMINDER, db.taskPostponementDao()
                .getForTaskSync(task.id).get(0).kind);
    }

    @Test
    public void dismissReminderLeavesTaskStatusUntouched() throws Exception {
        assertTrue(doLater(LocalDateTime.of(2026, 5, 20, 18, 0)).isSuccess());

        assertTrue(dismiss().isSuccess());

        assertEquals(TaskEntity.STATUS_TODO, db.taskDao().getByIdSync(task.id).status);
        TaskReminderEntity reminder = db.taskReminderDao().getForTaskSync(task.id).get(0);
        assertEquals(TaskReminderEntity.STATUS_DISMISSED, reminder.status);

        // Repeated dismissal is idempotent and never resurrects a reminder.
        assertTrue(dismiss().isSuccess());
        assertEquals(TaskReminderEntity.STATUS_DISMISSED,
                db.taskReminderDao().getForTaskSync(task.id).get(0).status);
    }

    @Test
    public void scheduleOneOffUsesUniqueWorkPerReminderIdentity() throws Exception {
        long now = System.currentTimeMillis();
        long firstTrigger = now + TimeUnit.HOURS.toMillis(1);
        long secondTrigger = now + TimeUnit.HOURS.toMillis(2);

        ReminderScheduler.scheduleOneOff(context, task, DATE.toString(), firstTrigger,
                TaskReminderEntity.SOURCE_DO_LATER, "BUSY");
        String firstName = ReminderScheduler.oneOffWorkName(
                task.id, DATE.toString(), firstTrigger, TaskReminderEntity.SOURCE_DO_LATER);
        assertEquals(1, workInfos(firstName).size());
        assertEquals(WorkInfo.State.ENQUEUED, workInfos(firstName).get(0).getState());

        // The same identity replaces rather than duplicates.
        ReminderScheduler.scheduleOneOff(context, task, DATE.toString(), firstTrigger,
                TaskReminderEntity.SOURCE_DO_LATER, "BUSY");
        assertEquals(1, workInfos(firstName).size());

        ReminderScheduler.scheduleOneOff(context, task, DATE.toString(), secondTrigger,
                TaskReminderEntity.SOURCE_DO_LATER, "BUSY");
        String secondName = ReminderScheduler.oneOffWorkName(
                task.id, DATE.toString(), secondTrigger, TaskReminderEntity.SOURCE_DO_LATER);
        assertEquals(1, workInfos(secondName).size());
        assertFalse(firstName.equals(secondName));
    }

    @Test
    public void rescheduleOneOffsRestoresFutureRowsAndSkipsPastRows() throws Exception {
        long now = System.currentTimeMillis();
        long futureTrigger = now + TimeUnit.HOURS.toMillis(3);
        long pastTrigger = now - TimeUnit.HOURS.toMillis(3);
        insertReminder(futureTrigger);
        insertReminder(pastTrigger);

        ReminderScheduler.rescheduleOneOffs(context, db, now);

        String futureName = ReminderScheduler.oneOffWorkName(
                task.id, DATE.toString(), futureTrigger, TaskReminderEntity.SOURCE_DO_LATER);
        String pastName = ReminderScheduler.oneOffWorkName(
                task.id, DATE.toString(), pastTrigger, TaskReminderEntity.SOURCE_DO_LATER);
        assertEquals(1, workInfos(futureName).size());
        assertTrue("A reminder that already fired must not be re-delivered",
                workInfos(pastName).isEmpty());
    }

    @Test
    public void todoReminderOffersDoLaterAndStopChoosers() {
        Notification notification = reminderFor(TaskEntity.STATUS_TODO);

        Intent doLater = chooserIntent(notification, R.string.do_later_action);
        Intent stop = chooserIntent(notification, R.string.stop_action);

        assertEquals(TaskQuickActionActivity.class.getName(),
                doLater.getComponent().getClassName());
        assertEquals(TaskQuickActionActivity.ACTION_DO_LATER,
                doLater.getStringExtra(TaskQuickActionActivity.EXTRA_ACTION));
        assertEquals(TaskEntity.STATUS_TODO,
                doLater.getStringExtra(TaskQuickActionActivity.EXTRA_STATUS));
        assertEquals(task.id, doLater.getLongExtra(
                TaskQuickActionActivity.EXTRA_TASK_ID, -1L));
        assertEquals(DATE.toString(), doLater.getStringExtra(
                TaskQuickActionActivity.EXTRA_DATE));

        assertEquals(TaskQuickActionActivity.ACTION_STOP,
                stop.getStringExtra(TaskQuickActionActivity.EXTRA_ACTION));
        assertFalse("Do Later and Stop must not share PendingIntent identity",
                doLater.filterEquals(stop));
        assertNotNull(doLater.getData());
        assertEquals(DATE.toString(), doLater.getData().getPathSegments().get(1));
    }

    @Test
    public void inProgressReminderOffersDoLaterInsteadOfStop() {
        Notification notification = reminderFor(TaskEntity.STATUS_IN_PROGRESS);

        assertNotNull(chooserIntent(notification, R.string.do_later_action));
        assertNull("In-progress reminders do not offer Stop", findAction(
                notification, context.getString(R.string.stop_action)));
    }

    @Test
    public void notificationNoLongerOffersLegacySnooze() {
        Notification notification = reminderFor(TaskEntity.STATUS_TODO);

        assertNull("Do Later replaces the transitional notification Snooze",
                findAction(notification, context.getString(R.string.snooze_action)));
        assertNotNull(findAction(notification, context.getString(R.string.do_later_action)));
        assertNotNull(findAction(notification, context.getString(R.string.stop_action)));
    }

    @Test
    public void stopChoicesMatchTheApprovedLifecycle() {
        assertFalse(StopReminderBottomSheet.canPause(TaskEntity.STATUS_TODO));
        assertTrue(StopReminderBottomSheet.canCancel(TaskEntity.STATUS_TODO));

        assertTrue(StopReminderBottomSheet.canPause(TaskEntity.STATUS_IN_PROGRESS));
        assertTrue(StopReminderBottomSheet.canCancel(TaskEntity.STATUS_IN_PROGRESS));

        assertFalse(StopReminderBottomSheet.canPause(TaskEntity.STATUS_PAUSED));
        assertTrue(StopReminderBottomSheet.canCancel(TaskEntity.STATUS_PAUSED));

        assertFalse(StopReminderBottomSheet.canPause(TaskEntity.STATUS_DONE));
        assertFalse(StopReminderBottomSheet.canCancel(TaskEntity.STATUS_DONE));
    }

    @Test
    public void chooserIntentsForDifferentOccurrencesDoNotCollide() {
        Notification first = reminderFor(TaskEntity.STATUS_TODO);
        Intent firstStop = chooserIntent(first, R.string.stop_action);
        Notification nextDay = reminderFor(DATE.plusDays(1), TaskEntity.STATUS_TODO);
        Intent nextDayStop = chooserIntent(nextDay, R.string.stop_action);

        assertFalse("Two occurrences must not share a chooser PendingIntent",
                firstStop.filterEquals(nextDayStop));
        assertEquals(DATE.toString(), firstStop.getStringExtra(
                TaskQuickActionActivity.EXTRA_DATE));
        assertEquals(DATE.plusDays(1).toString(), nextDayStop.getStringExtra(
                TaskQuickActionActivity.EXTRA_DATE));
    }

    private Notification reminderFor(String status) {
        return reminderFor(DATE, status);
    }

    private Notification reminderFor(LocalDate date, String status) {
        shadowOf((Application) context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        NotificationHelper.showTaskReminder(context, task, date, status);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification notification = shadowOf(manager)
                .getNotification(NotificationHelper.notificationId(task.id));
        assertNotNull(notification);
        return notification;
    }

    private Intent chooserIntent(Notification notification, int labelRes) {
        Notification.Action action = findAction(notification, context.getString(labelRes));
        assertNotNull("Missing notification action", action);
        return shadowOf(action.actionIntent).getSavedIntent();
    }

    private Notification.Action findAction(Notification notification, String label) {
        if (notification.actions == null) {
            return null;
        }
        for (Notification.Action action : notification.actions) {
            if (action.title != null && label.contentEquals(action.title)) {
                return action;
            }
        }
        return null;
    }

    private void insertReminder(long triggerAt) {
        TaskReminderEntity reminder = new TaskReminderEntity();
        reminder.taskId = task.id;
        reminder.occurrenceDate = DATE.toString();
        reminder.triggerAtEpochMillis = triggerAt;
        reminder.reminderType = TaskReminderEntity.REMINDER_NOTIFICATION;
        reminder.status = TaskReminderEntity.STATUS_SCHEDULED;
        reminder.source = TaskReminderEntity.SOURCE_DO_LATER;
        reminder.createdAt = "2026-05-20T10:00:00";
        reminder.updatedAt = "2026-05-20T10:00:00";
        db.taskReminderDao().insert(reminder);
    }

    private LifecycleResult doLater(LocalDateTime trigger) throws Exception {
        final LifecycleResult[] result = new LifecycleResult[1];
        repository.doLater(task.id, DATE, trigger, "BUSY", "", new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult value) {
                result[0] = value;
            }

            @Override
            public void onError(String message) {
            }
        });
        assertTrue(await(() -> result[0] != null));
        return result[0];
    }

    private LifecycleResult dismiss() throws Exception {
        final LifecycleResult[] result = new LifecycleResult[1];
        repository.dismissReminder(task.id, DATE, new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult value) {
                result[0] = value;
            }

            @Override
            public void onError(String message) {
            }
        });
        assertTrue(await(() -> result[0] != null));
        return result[0];
    }

    private List<WorkInfo> workInfos(String uniqueName) throws Exception {
        return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(uniqueName)
                .get(5, TimeUnit.SECONDS);
    }

    private boolean await(Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 5_000L;
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            if (Boolean.TRUE.equals(condition.call())) {
                return true;
            }
            Thread.sleep(10L);
        }
        shadowOf(Looper.getMainLooper()).idle();
        if (!Boolean.TRUE.equals(condition.call())) {
            fail("Timed out waiting for the repository result");
        }
        return true;
    }
}

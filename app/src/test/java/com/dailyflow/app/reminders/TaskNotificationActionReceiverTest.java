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
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.BootCountProvider;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Proves a reminder action performs the lifecycle change immediately, without a
 * reason/note sheet, and stays idempotent when the same broadcast arrives twice.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskNotificationActionReceiverTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final int BOOT_COUNT = 7;

    private AppDatabase db;
    private TaskNotificationActionReceiver receiver;
    private TaskEntity task;
    private Context context;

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
        TaskLifecycleRepository repository = constructor.newInstance(context, db,
                (BootCountProvider) () -> BOOT_COUNT);
        receiver = new TaskNotificationActionReceiver(repository);
        long categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        task = new TaskEntity();
        task.categoryId = categoryId;
        task.title = "Draft the outline";
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = "NONE";
        task.startDate = DATE.toString();
        task.status = TaskEntity.STATUS_TODO;
        task.createdAt = "2026-05-01T08:00:00";
        task.id = db.taskDao().insert(task);
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void startActionRunsImmediately() throws Exception {
        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_START));

        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() != null));
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, completion().status);
    }

    @Test
    public void pauseActionStopsTimerWithoutReason() throws Exception {
        startRunningTask();

        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_PAUSE));

        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() == null));
        TaskCompletionEntity paused = completion();
        assertEquals(TaskEntity.STATUS_PAUSED, paused.status);
        assertFalse("Pause must be written immediately", paused.pausedAt.isEmpty());
    }

    @Test
    public void resumeActionStartsANewSession() throws Exception {
        startRunningTask();
        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_PAUSE));
        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() == null));

        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_RESUME));

        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() != null));
        assertEquals(TaskEntity.STATUS_IN_PROGRESS, completion().status);
        assertEquals(2, sessions().size());
    }

    @Test
    public void duplicateCompleteCreatesOneEventAndOneClosedSession() throws Exception {
        startRunningTask();

        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_COMPLETE));
        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_COMPLETE));

        assertTrue(await(() -> TaskEntity.STATUS_DONE.equals(completion().status)));
        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() == null));
        assertEquals(1, countEvents(TaskActivityEventEntity.TYPE_COMPLETED));
        List<TaskTimeSessionEntity> sessions = sessions();
        assertEquals(1, sessions.size());
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED, sessions.get(0).state);
    }

    @Test
    public void unsupportedActionChangesNothing() throws Exception {
        receiver.onReceive(context, intent("com.dailyflow.app.action.UNKNOWN"));

        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertNull(completion());
    }

    @Test
    public void unsupportedActionStillFinishesPendingResult() throws Exception {
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(receiver, pending);

        receiver.onReceive(context, intent("com.dailyflow.app.action.UNKNOWN"));

        assertTrue(shadowOf(pending).getFuture().isDone());
        assertNull(db.taskTimeSessionDao().getActiveSync());
    }

    @Test
    public void incompleteIntentStillFinishesPendingResult() throws Exception {
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(receiver, pending);

        Intent missingDate = new Intent(context, TaskNotificationActionReceiver.class);
        missingDate.setAction(TaskNotificationActionReceiver.ACTION_START);
        missingDate.putExtra(TaskNotificationActionReceiver.EXTRA_TASK_ID, task.id);
        receiver.onReceive(context, missingDate);

        assertTrue(shadowOf(pending).getFuture().isDone());
        assertNull(db.taskTimeSessionDao().getActiveSync());
    }

    @Test
    public void todoReminderOffersStart() {
        List<String> actions = reminderActions(TaskEntity.STATUS_TODO);

        assertTrue(actions.contains(label(R.string.start_task)));
        assertFalse(actions.contains(label(R.string.pause_task)));
        assertFalse(actions.contains(label(R.string.resume_task)));
        assertFalse(actions.contains(label(R.string.complete_task)));
    }

    @Test
    public void inProgressReminderOffersPauseAndComplete() {
        List<String> actions = reminderActions(TaskEntity.STATUS_IN_PROGRESS);

        assertTrue(actions.contains(label(R.string.pause_task)));
        assertTrue(actions.contains(label(R.string.complete_task)));
        assertFalse(actions.contains(label(R.string.start_task)));
        assertFalse(actions.contains(label(R.string.resume_task)));
    }

    @Test
    public void pausedReminderOffersResumeAndComplete() {
        List<String> actions = reminderActions(TaskEntity.STATUS_PAUSED);

        assertTrue(actions.contains(label(R.string.resume_task)));
        assertTrue(actions.contains(label(R.string.complete_task)));
        assertFalse(actions.contains(label(R.string.start_task)));
        assertFalse(actions.contains(label(R.string.pause_task)));
    }

    @Test
    public void pendingResultFinishesOnSuccess() throws Exception {
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(receiver, pending);

        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_START));

        assertTrue(await(() -> shadowOf(pending).getFuture().isDone()));
        assertNotNull(db.taskTimeSessionDao().getActiveSync());
    }

    @Test
    public void pendingResultFinishesWhenRepositoryReturnsNoActiveSession() throws Exception {
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(receiver, pending);

        // Pause without a running session is a non-success result, not an exception.
        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_PAUSE));

        assertTrue(await(() -> shadowOf(pending).getFuture().isDone()));
    }

    @Test
    public void pendingResultFinishesWhenRepositoryReportsError() throws Exception {
        TaskNotificationActionReceiver erroring = new TaskNotificationActionReceiver(
                (TaskLifecycleRepository) null) {
            @Override
            void dispatch(TaskLifecycleRepository repository, String action, long taskId,
                          LocalDate date, Callback<LifecycleResult> callback) {
                callback.onError("repository failed");
            }
        };
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(erroring, pending);

        erroring.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_START));

        assertTrue(shadowOf(pending).getFuture().isDone());
    }

    @Test
    public void pendingResultFinishesWhenDispatchThrows() throws Exception {
        TaskNotificationActionReceiver throwing = new TaskNotificationActionReceiver(
                (TaskLifecycleRepository) null) {
            @Override
            void dispatch(TaskLifecycleRepository repository, String action, long taskId,
                          LocalDate date, Callback<LifecycleResult> callback) {
                throw new IllegalStateException("dispatch failed");
            }
        };
        BroadcastReceiver.PendingResult pending = newPendingResult();
        attachPendingResult(throwing, pending);

        throwing.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_START));

        assertTrue(shadowOf(pending).getFuture().isDone());
    }

    @Test
    public void actionsForDifferentTaskOccurrencesUseDistinctPendingIntents() {
        Notification firstTask = reminderFor(7L, DATE, TaskEntity.STATUS_IN_PROGRESS);
        // Same notification id and request code as task 7 because ids collide modulo 1M.
        Notification farTask = reminderFor(1_000_007L, DATE, TaskEntity.STATUS_IN_PROGRESS);

        Intent firstPause = actionIntent(firstTask, R.string.pause_task);
        Intent farPause = actionIntent(farTask, R.string.pause_task);
        assertFalse("Different tasks must not share PendingIntent identity",
                firstPause.filterEquals(farPause));
        assertEquals("7", firstPause.getData().getPathSegments().get(0));
        assertEquals("1000007", farPause.getData().getPathSegments().get(0));
        assertEquals(7L, firstPause.getLongExtra(
                TaskNotificationActionReceiver.EXTRA_TASK_ID, -1L));
        assertEquals(1_000_007L, farPause.getLongExtra(
                TaskNotificationActionReceiver.EXTRA_TASK_ID, -1L));
        assertEquals(DATE.toString(), firstPause.getStringExtra(
                TaskNotificationActionReceiver.EXTRA_DATE));
        assertEquals(DATE.toString(), farPause.getStringExtra(
                TaskNotificationActionReceiver.EXTRA_DATE));

        Notification nextDay = reminderFor(7L, DATE.plusDays(1), TaskEntity.STATUS_IN_PROGRESS);
        Intent nextDayPause = actionIntent(nextDay, R.string.pause_task);
        assertFalse("Different occurrences must not share PendingIntent identity",
                firstPause.filterEquals(nextDayPause));
        assertEquals(DATE.plusDays(1).toString(),
                nextDayPause.getData().getPathSegments().get(1));
        assertEquals(TaskNotificationActionReceiver.ACTION_PAUSE,
                nextDayPause.getAction());
    }

    @Test
    public void actionTypeIsPartOfPendingIntentIdentity() {
        Notification paused = reminderFor(7L, DATE, TaskEntity.STATUS_PAUSED);

        Intent resume = actionIntent(paused, R.string.resume_task);
        Intent complete = actionIntent(paused, R.string.complete_task);

        assertFalse(resume.filterEquals(complete));
        assertEquals(TaskNotificationActionReceiver.ACTION_RESUME, resume.getAction());
        assertEquals(TaskNotificationActionReceiver.ACTION_COMPLETE, complete.getAction());
    }

    @Test
    public void postingAnotherOccurrenceDoesNotRewriteTheFirstActionIntent() {
        Notification first = reminderFor(7L, DATE, TaskEntity.STATUS_IN_PROGRESS);
        Notification nextDay = reminderFor(7L, DATE.plusDays(1), TaskEntity.STATUS_IN_PROGRESS);

        Intent firstPause = actionIntent(first, R.string.pause_task);
        Intent nextDayPause = actionIntent(nextDay, R.string.pause_task);

        assertFalse("Two occurrences must not reuse one PendingIntent",
                firstPause.filterEquals(nextDayPause));
        assertEquals(DATE.toString(), firstPause.getStringExtra(
                TaskNotificationActionReceiver.EXTRA_DATE));
        assertEquals(DATE.plusDays(1).toString(), nextDayPause.getStringExtra(
                TaskNotificationActionReceiver.EXTRA_DATE));
        assertEquals(7L, firstPause.getLongExtra(
                TaskNotificationActionReceiver.EXTRA_TASK_ID, -1L));
        assertEquals(7L, nextDayPause.getLongExtra(
                TaskNotificationActionReceiver.EXTRA_TASK_ID, -1L));
    }

    @Test
    public void missedAlarmContentIntentCarriesOccurrenceIdentity() {
        Notification first = missedAlarmFor(7L, DATE);
        Notification nextDay = missedAlarmFor(7L, DATE.plusDays(1));

        Intent firstOpen = shadowOf(first.contentIntent).getSavedIntent();
        Intent nextDayOpen = shadowOf(nextDay.contentIntent).getSavedIntent();

        assertFalse(firstOpen.filterEquals(nextDayOpen));
        assertEquals(DATE.toString(), firstOpen.getStringExtra(AlarmReceiver.EXTRA_DATE));
        assertEquals(DATE.plusDays(1).toString(),
                nextDayOpen.getStringExtra(AlarmReceiver.EXTRA_DATE));
    }

    @Test
    public void alarmNotificationActionsCarryOccurrenceIdentity() throws Exception {
        Notification first = alarmNotificationFor(7L, DATE);
        Notification nextDay = alarmNotificationFor(7L, DATE.plusDays(1));

        Intent firstDone = actionIntent(first, R.string.mark_done_action);
        Intent nextDayDone = actionIntent(nextDay, R.string.mark_done_action);

        assertFalse("Alarm actions for two occurrences must not share identity",
                firstDone.filterEquals(nextDayDone));
        assertEquals(DATE.toString(), firstDone.getStringExtra(AlarmReceiver.EXTRA_DATE));
        assertEquals(DATE.plusDays(1).toString(),
                nextDayDone.getStringExtra(AlarmReceiver.EXTRA_DATE));
    }

    private Notification reminderFor(long taskId, LocalDate date, String status) {
        TaskEntity entity = new TaskEntity();
        entity.id = taskId;
        entity.title = "Task " + taskId;
        entity.taskType = TaskEntity.TYPE_ONE_TIME;
        shadowOf((Application) context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        NotificationHelper.showTaskReminder(context, entity, date, status);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification notification = shadowOf(manager)
                .getNotification(NotificationHelper.notificationId(taskId));
        assertNotNull(notification);
        return notification;
    }

    private Notification missedAlarmFor(long taskId, LocalDate date) {
        shadowOf((Application) context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        NotificationHelper.showMissedAlarm(context, taskId, date);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification notification = shadowOf(manager)
                .getNotification(NotificationHelper.notificationId(taskId));
        assertNotNull(notification);
        return notification;
    }

    private Notification alarmNotificationFor(long taskId, LocalDate date) throws Exception {
        AlarmService service = Robolectric.buildService(AlarmService.class).create().get();
        setField(service, "taskId", taskId);
        setField(service, "date", date);
        Method build = AlarmService.class.getDeclaredMethod("buildNotification", String.class);
        build.setAccessible(true);
        return (Notification) build.invoke(service, "Alarm");
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private Intent actionIntent(Notification notification, int labelRes) {
        String label = context.getString(labelRes);
        assertNotNull(notification.actions);
        for (Notification.Action action : notification.actions) {
            if (label.contentEquals(action.title)) {
                return shadowOf(action.actionIntent).getSavedIntent();
            }
        }
        fail("Missing notification action: " + label);
        return null;
    }

    private BroadcastReceiver.PendingResult newPendingResult() throws Exception {
        Class<?> shadowClass = Class.forName("org.robolectric.shadows.ShadowBroadcastPendingResult");
        Method create = shadowClass.getDeclaredMethod(
                "create", int.class, String.class, Bundle.class, boolean.class);
        create.setAccessible(true);
        return (BroadcastReceiver.PendingResult) create.invoke(null, 0, null, null, false);
    }

    private void attachPendingResult(BroadcastReceiver receiver,
                                     BroadcastReceiver.PendingResult pending) throws Exception {
        for (Field field : BroadcastReceiver.class.getDeclaredFields()) {
            if (BroadcastReceiver.PendingResult.class.equals(field.getType())) {
                field.setAccessible(true);
                field.set(receiver, pending);
                return;
            }
        }
        throw new IllegalStateException("BroadcastReceiver pending result field not found");
    }

    private List<String> reminderActions(String status) {
        shadowOf((Application) context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        NotificationHelper.showTaskReminder(context, task, DATE, status);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification notification = shadowOf(manager)
                .getNotification(NotificationHelper.notificationId(task.id));
        assertNotNull(notification);
        List<String> titles = new ArrayList<>();
        if (notification.actions != null) {
            for (Notification.Action action : notification.actions) {
                titles.add(String.valueOf(action.title));
            }
        }
        return titles;
    }

    private String label(int resId) {
        return context.getString(resId);
    }

    private void startRunningTask() throws Exception {
        receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_START));
        assertTrue(await(() -> db.taskTimeSessionDao().getActiveSync() != null));
        assertNotNull(completion());
    }

    private Intent intent(String action) {
        Intent intent = new Intent(context, TaskNotificationActionReceiver.class);
        intent.setAction(action);
        intent.putExtra(TaskNotificationActionReceiver.EXTRA_TASK_ID, task.id);
        intent.putExtra(TaskNotificationActionReceiver.EXTRA_DATE, DATE.toString());
        return intent;
    }

    private TaskCompletionEntity completion() {
        return db.completionDao().getForDateSync(task.id, DATE.toString());
    }

    private List<TaskTimeSessionEntity> sessions() {
        return db.taskTimeSessionDao().getForOccurrenceSync(task.id, DATE.toString());
    }

    private int countEvents(String type) {
        int count = 0;
        for (TaskActivityEventEntity event : db.taskActivityEventDao().getForTaskSync(task.id)) {
            if (type.equals(event.type)) {
                count++;
            }
        }
        return count;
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
        return Boolean.TRUE.equals(condition.call());
    }
}

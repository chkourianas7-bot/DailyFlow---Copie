package com.dailyflow.app.reminders;

import android.content.Context;

import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.ThemeManager;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Schedules one flexible WorkManager job per task. WorkManager is not an exact alarm
 * API, so delivery is intentionally best-effort (typically within a few minutes).
 */
public final class ReminderScheduler {

    public static final String WORK_TAG = "dailyflow_reminder_work";
    public static final String UNIQUE_PREFIX = "dailyflow_reminder_";
    public static final String ONE_OFF_PREFIX = "dailyflow_reminder_oneoff_";
    public static final String INPUT_TASK_ID = "input_task_id";
    public static final String INPUT_DATE = "input_date";

    private ReminderScheduler() {
    }

    public static void schedule(Context context, TaskEntity task) {
        if (task == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (!task.reminderEnabled
                || task.isArchived
                || !ThemeManager.notificationsEnabled(appContext)
                || (!ScheduleEngine.isRecurring(task)
                && TaskEntity.STATUS_DONE.equals(task.status))) {
            cancel(appContext, task.id);
            return;
        }

        // Alarms and notifications use different OS APIs; only one should be live.
        if (AlarmScheduler.usesAlarm(task)) {
            WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_PREFIX + task.id);
            AlarmScheduler.schedule(appContext, task);
            return;
        }

        AlarmScheduler.cancel(appContext, task.id);
        if (!NotificationHelper.canPostNotifications(appContext)) {
            cancelWork(appContext, task.id);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = nextTrigger(task, now);
        if (next == null) {
            cancelWork(appContext, task.id);
            return;
        }

        long delayMillis = Math.max(0L, Duration.between(now, next).toMillis());
        Data input = new Data.Builder()
                .putLong(INPUT_TASK_ID, task.id)
                .putString(INPUT_DATE, next.toLocalDate().toString())
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ReminderWorker.class)
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(input)
                .addTag(WORK_TAG)
                .build();

        WorkManager.getInstance(appContext).enqueueUniqueWork(
                UNIQUE_PREFIX + task.id,
                ExistingWorkPolicy.REPLACE,
                request);
    }

    /**
     * Schedules the one-off reminder created by Do Later (and later overdue rescheduling).
     * It uses a work name derived from the reminder row's identity, so it never collides
     * with the task's normal unique reminder work. Alarm tasks use the exact-alarm path.
     */
    public static void scheduleOneOff(Context context, TaskEntity task, String date,
                                      long triggerAt, String source, String reasonCode) {
        if (context == null || task == null || task.isArchived || !task.reminderEnabled
                || date == null || date.trim().isEmpty() || triggerAt <= 0L) {
            return;
        }
        Context appContext = context.getApplicationContext();
        if (!ThemeManager.notificationsEnabled(appContext)) {
            return;
        }
        LocalDate occurrenceDate = DateUtils.parseDate(date);
        if (occurrenceDate == null) {
            return;
        }

        LocalDateTime trigger = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(triggerAt), ZoneId.systemDefault());
        if (AlarmScheduler.usesAlarm(task)) {
            AlarmScheduler.set(appContext, task.id, occurrenceDate, trigger);
            return;
        }

        long delayMillis = Math.max(0L, triggerAt - System.currentTimeMillis());
        Data input = new Data.Builder()
                .putLong(INPUT_TASK_ID, task.id)
                .putString(INPUT_DATE, date)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ReminderWorker.class)
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(input)
                .addTag(WORK_TAG)
                .build();
        WorkManager.getInstance(appContext).enqueueUniqueWork(
                oneOffWorkName(task.id, date, triggerAt, source),
                ExistingWorkPolicy.REPLACE,
                request);
    }

    static String oneOffWorkName(long taskId, String date, long triggerAt, String source) {
        return ONE_OFF_PREFIX + taskId + "_" + date + "_" + triggerAt + "_"
                + (source == null ? "" : source);
    }

    private static void cancelWork(Context context, long taskId) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(UNIQUE_PREFIX + taskId);
    }

    public static LocalDateTime nextTrigger(TaskEntity task, LocalDateTime now) {
        if (task == null || !task.reminderEnabled || task.isArchived) {
            return null;
        }
        LocalTime time = DateUtils.parseTime(task.reminderTime);
        LocalDate start = DateUtils.parseDate(task.startDate);
        if (time == null || start == null) {
            return null;
        }
        LocalDate due = DateUtils.parseDate(task.dueDate);
        LocalDate candidate = now.toLocalDate().isAfter(start) ? now.toLocalDate() : start;

        for (int i = 0; i < 740; i++) {
            LocalDate date = candidate.plusDays(i);
            if (due != null && date.isAfter(due)) {
                break;
            }
            if (ScheduleEngine.isScheduledOn(task, date)) {
                LocalDateTime trigger = date.atTime(time);
                if (trigger.isAfter(now.plusSeconds(30))) {
                    return trigger;
                }
            }
            if (!ScheduleEngine.isRecurring(task) && date.isAfter(start)) {
                break;
            }
        }
        return null;
    }

    public static void cancel(Context context, long taskId) {
        cancelWork(context, taskId);
        AlarmScheduler.cancel(context, taskId);
    }

    public static void cancelAll(Context context) {
        cancelAllWork(context);
        AlarmScheduler.cancelAll(context);
    }

    private static void cancelAllWork(Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelAllWorkByTag(WORK_TAG);
    }

    public static void rescheduleAll(Context context) {
        rescheduleAll(context, null);
    }

    public static void rescheduleAll(Context context, Runnable onFinished) {
        Context appContext = context.getApplicationContext();
        cancelAllWork(appContext);
        AlarmScheduler.cancelAll(appContext);
        boolean enabled = ThemeManager.notificationsEnabled(appContext);
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(appContext);
            List<TaskEntity> tasks = database.taskDao().getActiveSync();
            java.util.Set<String> usedSounds = new java.util.HashSet<>();
            usedSounds.add(AlarmSettings.getDefaultNotificationSound(appContext));
            for (TaskEntity task : tasks) {
                if (task.notificationSound != null && !task.notificationSound.isEmpty()) {
                    usedSounds.add(task.notificationSound);
                }
                AlarmScheduler.cancel(appContext, task.id);
                if (enabled) {
                    schedule(appContext, task);
                }
            }
            if (enabled) {
                rescheduleOneOffs(appContext, database, System.currentTimeMillis());
            }
            SoundResolver.cleanupChannels(appContext, usedSounds);
            if (onFinished != null) {
                AppExecutors.getInstance().mainThread().post(onFinished);
            }
        });
    }

    /**
     * Re-enqueues future one-off Do Later reminders after boot, a time change or an app
     * update. Past rows are left alone: they already fired (or were missed) and must not
     * be re-delivered.
     */
    static void rescheduleOneOffs(Context context, AppDatabase database, long now) {
        for (TaskReminderEntity reminder : database.taskReminderDao().getPendingSync()) {
            if (reminder.triggerAtEpochMillis <= now) {
                continue;
            }
            TaskEntity task = database.taskDao().getByIdSync(reminder.taskId);
            if (task == null) {
                continue;
            }
            scheduleOneOff(context, task, reminder.occurrenceDate,
                    reminder.triggerAtEpochMillis, reminder.source, reminder.reasonCode);
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        // rescheduleAll cancels everything when notifications are off and rebuilds
        // both work and exact alarms when they are on.
        rescheduleAll(context);
    }
}

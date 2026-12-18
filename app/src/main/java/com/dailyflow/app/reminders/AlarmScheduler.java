package com.dailyflow.app.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.dailyflow.app.data.entity.TaskEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Exact alarms for tasks whose reminder type is ALARM.
 *
 * <p>AlarmManager is used instead of WorkManager because WorkManager cannot
 * guarantee the minute-accurate delivery an alarm needs. When the app is not
 * allowed to schedule exact alarms the call degrades to an inexact alarm instead
 * of losing the reminder.
 */
public final class AlarmScheduler {

    private static final String TAG = "AlarmScheduler";
    private static final int REQUEST_OFFSET = 200_000;
    private static final int SNOOZE_REQUEST_OFFSET = 500_000;
    private static final String TRACKER_PREFS = "alarm_scheduler";
    private static final String TRACKER_IDS = "scheduled_ids";

    private AlarmScheduler() {
    }

    public static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        return manager != null && manager.canScheduleExactAlarms();
    }

    public static void schedule(Context context, TaskEntity task) {
        if (task == null || !usesAlarm(task)) {
            cancel(context, task == null ? 0 : task.id);
            return;
        }
        Context appContext = context.getApplicationContext();
        LocalDateTime next = ReminderScheduler.nextTrigger(task, LocalDateTime.now());
        if (next == null) {
            cancel(appContext, task.id);
            return;
        }
        if (task.isArchived) {
            cancel(appContext, task.id);
            return;
        }
        set(appContext, task.id, next.toLocalDate(), next);
    }

    public static boolean usesAlarm(TaskEntity task) {
        return task != null
                && task.reminderEnabled
                && TaskEntity.REMINDER_ALARM.equals(task.reminderType);
    }

    /** Schedules the fire intent for a specific moment. */
    public static void set(Context context, long taskId, LocalDate date, LocalDateTime trigger) {
        Context appContext = context.getApplicationContext();
        long triggerAt = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        PendingIntent operation = fireIntent(appContext, taskId, date);

        AlarmManager manager = appContext.getSystemService(AlarmManager.class);
        if (manager == null) {
            Log.w(TAG, "AlarmManager unavailable; alarm not scheduled");
            return;
        }
        try {
            if (canScheduleExact(appContext)) {
                PendingIntent showPending = PendingIntent.getActivity(
                        appContext, requestCode(taskId) + 1,
                        com.dailyflow.app.ui.alarm.AlarmActivity.intent(appContext, taskId, date),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                manager.setAlarmClock(
                        new AlarmManager.AlarmClockInfo(triggerAt, showPending), operation);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation);
            } else {
                manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation);
            }
        } catch (SecurityException exception) {
            Log.w(TAG, "Exact alarm permission missing; falling back to inexact", exception);
            manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation);
        }
        trackScheduled(appContext, taskId, true);
    }

    public static void scheduleSnooze(Context context, long taskId, LocalDate date, int minutes) {
        Context appContext = context.getApplicationContext();
        LocalDateTime trigger = LocalDateTime.now().plusMinutes(Math.max(1, minutes));
        long triggerAt = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        PendingIntent operation = snoozeIntent(appContext, taskId, date);
        AlarmManager manager = appContext.getSystemService(AlarmManager.class);
        if (manager == null) {
            return;
        }
        try {
            if (canScheduleExact(appContext)) {
                manager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, operation);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation);
            } else {
                manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation);
            }
        } catch (SecurityException exception) {
            manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation);
        }
        trackScheduled(appContext, taskId, true);
    }

    public static void cancel(Context context, long taskId) {
        Context appContext = context.getApplicationContext();
        AlarmManager manager = appContext.getSystemService(AlarmManager.class);
        if (manager != null) {
            manager.cancel(fireIntent(appContext, taskId, LocalDate.now()));
            manager.cancel(snoozeIntent(appContext, taskId, LocalDate.now()));
        }
        trackScheduled(appContext, taskId, false);
    }

    /**
     * Cancels every alarm this app scheduled, including tasks that were deleted or
     * replaced by a restore. The ids are tracked in preferences because
     * AlarmManager cannot enumerate its own pending alarms.
     */
    public static void cancelAll(Context context) {
        Context appContext = context.getApplicationContext();
        AlarmManager manager = appContext.getSystemService(AlarmManager.class);
        SharedPreferences prefs = appContext.getSharedPreferences(
                TRACKER_PREFS, Context.MODE_PRIVATE);
        Set<String> ids = new HashSet<>(prefs.getStringSet(TRACKER_IDS,
                Collections.emptySet()));
        if (manager != null) {
            for (String value : ids) {
                try {
                    long taskId = Long.parseLong(value);
                    manager.cancel(fireIntent(appContext, taskId, LocalDate.now()));
                    manager.cancel(snoozeIntent(appContext, taskId, LocalDate.now()));
                } catch (NumberFormatException ignored) {
                    // Skip a corrupt tracker entry.
                }
            }
        }
        prefs.edit().remove(TRACKER_IDS).apply();
    }

    private static void trackScheduled(Context context, long taskId, boolean scheduled) {
        if (taskId <= 0) {
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(
                TRACKER_PREFS, Context.MODE_PRIVATE);
        Set<String> ids = new HashSet<>(prefs.getStringSet(TRACKER_IDS,
                Collections.emptySet()));
        String key = String.valueOf(taskId);
        boolean changed = scheduled ? ids.add(key) : ids.remove(key);
        if (changed) {
            prefs.edit().putStringSet(TRACKER_IDS, ids).apply();
        }
    }

    private static int requestCode(long taskId) {
        return REQUEST_OFFSET + (int) (taskId % 100_000);
    }

    private static int snoozeRequestCode(long taskId) {
        return SNOOZE_REQUEST_OFFSET + (int) (taskId % 100_000);
    }

    private static PendingIntent fireIntent(Context context, long taskId, LocalDate date) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_FIRE);
        intent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        intent.putExtra(AlarmReceiver.EXTRA_DATE, date == null ? "" : date.toString());
        return PendingIntent.getBroadcast(
                context,
                requestCode(taskId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent snoozeIntent(Context context, long taskId, LocalDate date) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(AlarmReceiver.ACTION_FIRE);
        intent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        intent.putExtra(AlarmReceiver.EXTRA_DATE, date == null ? "" : date.toString());
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZED, true);
        return PendingIntent.getBroadcast(
                context,
                snoozeRequestCode(taskId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}

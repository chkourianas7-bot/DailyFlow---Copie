package com.dailyflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.ThemeManager;

import java.time.LocalDate;

/**
 * Entry point for an exact alarm. Verifies the task is still due before starting
 * the foreground service, so a stale alarm never rings.
 */
public class AlarmReceiver extends BroadcastReceiver {

    private static final String TAG = "AlarmReceiver";

    public static final String ACTION_FIRE = "com.dailyflow.app.action.ALARM_FIRE";
    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_DATE = "extra_date";
    public static final String EXTRA_SNOOZED = "extra_snoozed";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_FIRE.equals(intent.getAction())) {
            return;
        }
        long taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L);
        LocalDate date = DateUtils.parseDate(intent.getStringExtra(EXTRA_DATE));
        if (taskId <= 0 || date == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        PendingResult pendingResult = goAsync();
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                deliver(appContext, taskId, date);
            } catch (Exception exception) {
                Log.e(TAG, "Could not deliver alarm for task " + taskId, exception);
            } finally {
                pendingResult.finish();
            }
        });
    }

    private void deliver(Context context, long taskId, LocalDate date) {
        AppDatabase database = AppDatabase.getInstance(context);
        TaskEntity task = database.taskDao().getByIdSync(taskId);
        if (task == null || task.isArchived || !task.reminderEnabled) {
            return;
        }
        if (!AlarmScheduler.usesAlarm(task)) {
            return;
        }
        if (!ThemeManager.notificationsEnabled(context)) {
            return;
        }
        if (ScheduleEngine.isRecurring(task)) {
            if (!ScheduleEngine.isScheduledOn(task, date)) {
                AlarmScheduler.schedule(context, task);
                return;
            }
        } else if (!date.equals(DateUtils.parseDate(task.startDate))) {
            return;
        }

        TaskCompletionEntity completion =
                database.completionDao().getForDateSync(taskId, date.toString());
        if (completion != null && (TaskEntity.STATUS_DONE.equals(completion.status)
                || TaskEntity.STATUS_SKIPPED.equals(completion.status))) {
            // Do not ring, but keep the habit's next occurrence armed.
            if (ScheduleEngine.isRecurring(task)) {
                AlarmScheduler.schedule(context, task);
            }
            return;
        }

        Intent service = AlarmService.startIntent(context, taskId, date);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(service);
        } else {
            context.startService(service);
        }

        // Recurring definitions need their next exact alarm queued now, because the
        // task may not be reopened before the next occurrence.
        if (ScheduleEngine.isRecurring(task)) {
            AlarmScheduler.schedule(context, task);
        }
    }
}

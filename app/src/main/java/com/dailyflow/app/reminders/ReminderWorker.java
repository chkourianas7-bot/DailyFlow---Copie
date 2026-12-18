package com.dailyflow.app.reminders;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.ThemeManager;

import java.time.LocalDate;

public class ReminderWorker extends Worker {

    private static final String TAG = "ReminderWorker";

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        long taskId = getInputData().getLong(ReminderScheduler.INPUT_TASK_ID, -1L);
        String dateValue = getInputData().getString(ReminderScheduler.INPUT_DATE);
        if (taskId <= 0 || dateValue == null) {
            return Result.success();
        }

        Context context = getApplicationContext();
        try {
            AppDatabase database = AppDatabase.getInstance(context);
            TaskEntity task = database.taskDao().getByIdSync(taskId);
            if (task == null || task.isArchived || !task.reminderEnabled) {
                return Result.success();
            }
            LocalDate date = DateUtils.parseDate(dateValue);
            if (date == null || !ScheduleEngine.isScheduledOn(task, date)) {
                return Result.success();
            }

            TaskCompletionEntity completion =
                    database.completionDao().getForDateSync(taskId, dateValue);
            String status = effectiveStatus(task, completion);
            boolean inactive = TaskEntity.STATUS_DONE.equals(status)
                    || TaskEntity.STATUS_SKIPPED.equals(status)
                    || TaskEntity.STATUS_CANCELLED.equals(status);

            LocalDate today = LocalDate.now();
            if (!inactive && !date.isBefore(today)
                    && ThemeManager.notificationsEnabled(context)) {
                NotificationHelper.showTaskReminder(context, task, date, status);
            }

            // Recurring definitions need a fresh job for their next scheduled date.
            if (ScheduleEngine.isRecurring(task)) {
                ReminderScheduler.schedule(context, task);
            }
            return Result.success();
        } catch (Exception exception) {
            Log.e(TAG, "Unable to deliver reminder for task " + taskId, exception);
            return Result.failure();
        }
    }

    /**
     * Mirrors the lifecycle repository's effective status: a stored occurrence status
     * wins, otherwise a one-time task's own status applies, and recurring definitions
     * default to To Do.
     */
    private static String effectiveStatus(TaskEntity task, TaskCompletionEntity completion) {
        if (completion != null && completion.status != null
                && !completion.status.trim().isEmpty()) {
            return completion.status.trim();
        }
        if (task != null && !task.isRecurring() && task.status != null
                && !task.status.trim().isEmpty()) {
            return task.status.trim();
        }
        return TaskEntity.STATUS_TODO;
    }
}

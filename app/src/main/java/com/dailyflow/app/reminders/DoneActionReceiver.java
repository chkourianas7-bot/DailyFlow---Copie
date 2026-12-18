package com.dailyflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;

/**
 * Handles the "Mark done" notification action without opening the app.
 */
public class DoneActionReceiver extends BroadcastReceiver {

    public static final String ACTION_MARK_DONE = "com.dailyflow.app.action.MARK_DONE";
    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_DATE = "extra_date";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_MARK_DONE.equals(intent.getAction())) {
            return;
        }
        long taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L);
        String dateValue = intent.getStringExtra(EXTRA_DATE);
        LocalDate date = DateUtils.parseDate(dateValue);
        if (taskId <= 0 || date == null) {
            return;
        }
        PendingResult pendingResult = goAsync();
        TaskRepository.getInstance(context).setStatus(
                taskId,
                date,
                TaskEntity.STATUS_DONE,
                new com.dailyflow.app.data.repository.Callback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        NotificationHelper.cancel(context, taskId);
                        pendingResult.finish();
                    }

                    @Override
                    public void onError(String message) {
                        pendingResult.finish();
                    }
                });
    }
}

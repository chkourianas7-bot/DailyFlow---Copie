package com.dailyflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles the Snooze and Done buttons on the alarm notification and the alarm
 * screen. Both stop the ringing service first.
 */
public class AlarmActionReceiver extends BroadcastReceiver {

    public static final String ACTION_SNOOZE = "com.dailyflow.app.action.ALARM_SNOOZE";
    public static final String ACTION_DONE = "com.dailyflow.app.action.ALARM_DONE";
    public static final String ACTION_DISMISS = "com.dailyflow.app.action.ALARM_DISMISS";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        long taskId = intent.getLongExtra(AlarmReceiver.EXTRA_TASK_ID, -1L);
        LocalDate date = DateUtils.parseDate(intent.getStringExtra(AlarmReceiver.EXTRA_DATE));
        if (taskId <= 0 || date == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        AlarmService.stop(appContext);

        if (ACTION_SNOOZE.equals(intent.getAction())) {
            AlarmScheduler.scheduleSnooze(appContext, taskId, date,
                    AlarmSettings.getSnoozeMinutes(appContext));
            return;
        }
        if (ACTION_DISMISS.equals(intent.getAction())) {
            // Dismiss silences the alarm and leaves the task untouched.
            return;
        }
        if (!ACTION_DONE.equals(intent.getAction())) {
            return;
        }

        PendingResult pendingResult = goAsync();
        AtomicBoolean finished = new AtomicBoolean(false);
        Runnable finish = () -> {
            if (finished.compareAndSet(false, true)) {
                pendingResult.finish();
            }
        };
        try {
            TaskLifecycleRepository.getInstance(appContext).completeTask(
                    taskId, date,
                    new Callback<LifecycleResult>() {
                        @Override
                        public void onSuccess(LifecycleResult result) {
                            try {
                                if (result != null && result.isSuccess()) {
                                    NotificationHelper.cancel(appContext, taskId);
                                }
                            } finally {
                                finish.run();
                            }
                        }

                        @Override
                        public void onError(String message) {
                            finish.run();
                        }
                    });
        } catch (RuntimeException failure) {
            finish.run();
        }
    }
}

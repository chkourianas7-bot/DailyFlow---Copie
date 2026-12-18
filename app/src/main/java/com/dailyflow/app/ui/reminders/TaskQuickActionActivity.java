package com.dailyflow.app.ui.reminders;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.reminders.NotificationHelper;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Transparent host for the chooser actions a notification cannot decide on its own:
 * Do Later needs a time, and Stop needs a distinct outcome. The activity is opened from
 * the notification and finishes as soon as the sheet closes or the repository answers.
 */
public class TaskQuickActionActivity extends AppCompatActivity {

    public static final String EXTRA_ACTION = "extra_quick_action";
    public static final String EXTRA_STATUS = "extra_quick_status";
    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_DATE = "extra_date";

    public static final String ACTION_DO_LATER = "DO_LATER";
    public static final String ACTION_STOP = "STOP";

    private TaskLifecycleRepository repository;
    private long taskId;
    private LocalDate date;
    private String status;
    private TaskEntity task;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String action = getIntent().getStringExtra(EXTRA_ACTION);
        taskId = getIntent().getLongExtra(EXTRA_TASK_ID, -1L);
        date = DateUtils.parseDate(getIntent().getStringExtra(EXTRA_DATE));
        status = getIntent().getStringExtra(EXTRA_STATUS);
        if (status == null || status.trim().isEmpty()) {
            status = TaskEntity.STATUS_TODO;
        }
        if (taskId <= 0 || date == null
                || (!ACTION_DO_LATER.equals(action) && !ACTION_STOP.equals(action))) {
            finish();
            return;
        }

        Context appContext = getApplicationContext();
        repository = TaskLifecycleRepository.getInstance(this);
        String requestedAction = action;
        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity loaded = AppDatabase.getInstance(appContext)
                    .taskDao().getByIdSync(taskId);
            AppExecutors.getInstance().mainThread().post(() -> {
                if (loaded == null || isFinishing()) {
                    finish();
                    return;
                }
                task = loaded;
                if (ACTION_STOP.equals(requestedAction)) {
                    showStopSheet();
                } else {
                    showDoLaterSheet();
                }
            });
        });
    }

    private void showDoLaterSheet() {
        DoLaterBottomSheet sheet = DoLaterBottomSheet.newInstance(task.title, task.reminderTime);
        sheet.setListener(new DoLaterBottomSheet.Listener() {
            @Override
            public void onDoLater(LocalDateTime triggerAt, String reasonCode, String reasonText) {
                long triggerMillis = triggerAt.atZone(ZoneId.systemDefault())
                        .toInstant().toEpochMilli();
                repository.doLater(taskId, date, triggerAt, reasonCode, reasonText,
                        new Callback<LifecycleResult>() {
                            @Override
                            public void onSuccess(LifecycleResult result) {
                                if (result != null && result.isSuccess()) {
                                    NotificationHelper.cancel(getApplicationContext(), taskId);
                                    ReminderScheduler.scheduleOneOff(getApplicationContext(),
                                            task, date.toString(), triggerMillis,
                                            TaskReminderEntity.SOURCE_DO_LATER, reasonCode);
                                    toast(R.string.do_later_scheduled);
                                } else {
                                    toast(R.string.do_later_failed);
                                }
                                finish();
                            }

                            @Override
                            public void onError(String message) {
                                toast(R.string.do_later_failed);
                                finish();
                            }
                        });
            }

            @Override
            public void onDismissed() {
                finish();
            }
        });
        sheet.show(getSupportFragmentManager(), "do_later");
    }

    private void showStopSheet() {
        // The chooser was opened from a posted reminder notification, so dismissing that
        // reminder is always available. Pause and Cancel follow the approved lifecycle.
        boolean canDismiss = true;
        boolean canPause = StopReminderBottomSheet.canPause(status);
        boolean canCancel = StopReminderBottomSheet.canCancel(status);
        StopReminderBottomSheet sheet =
                StopReminderBottomSheet.newInstance(task.title, canDismiss, canPause, canCancel);
        sheet.setListener(new StopReminderBottomSheet.Listener() {
            @Override
            public void onDismissReminder() {
                repository.dismissReminder(taskId, date, new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        if (result != null && result.isSuccess()) {
                            NotificationHelper.cancel(getApplicationContext(), taskId);
                        }
                        toast(result != null && result.isSuccess()
                                ? R.string.reminder_dismissed : R.string.quick_action_failed);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        toast(R.string.quick_action_failed);
                        finish();
                    }
                });
            }

            @Override
            public void onPauseTask() {
                repository.pauseTask(taskId, date, new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        if (result != null && result.isSuccess()) {
                            NotificationHelper.cancel(getApplicationContext(), taskId);
                        }
                        toast(result != null && result.isSuccess()
                                ? R.string.task_paused_message : R.string.quick_action_failed);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        toast(R.string.quick_action_failed);
                        finish();
                    }
                });
            }

            @Override
            public void onCancelTask() {
                repository.cancelTask(taskId, date, new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        if (result != null && result.isSuccess()) {
                            NotificationHelper.cancel(getApplicationContext(), taskId);
                        }
                        toast(result != null && result.isSuccess()
                                ? R.string.task_cancelled_message : R.string.quick_action_failed);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        toast(R.string.quick_action_failed);
                        finish();
                    }
                });
            }

            @Override
            public void onDismissed() {
                finish();
            }
        });
        sheet.show(getSupportFragmentManager(), "stop_reminder");
    }

    private void toast(int messageRes) {
        Toast.makeText(getApplicationContext(), messageRes, Toast.LENGTH_SHORT).show();
    }
}

package com.dailyflow.app.ui.alarm;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.AlarmReceiver;
import com.dailyflow.app.reminders.AlarmScheduler;
import com.dailyflow.app.reminders.AlarmService;
import com.dailyflow.app.reminders.AlarmSettings;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.google.android.material.button.MaterialButton;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Locale;

/**
 * Full-screen alarm. It cannot be dismissed silently: Done writes the completion
 * record, Snooze re-schedules the alarm, and the back gesture does neither but
 * still stops the sound so the phone never rings forever.
 */
public class AlarmActivity extends AppCompatActivity {

    public static Intent intent(Context context, long taskId, LocalDate date) {
        Intent intent = new Intent(context, AlarmActivity.class);
        intent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        intent.putExtra(AlarmReceiver.EXTRA_DATE, date == null ? "" : date.toString());
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return intent;
    }

    private long taskId;
    private LocalDate date;
    private boolean handled;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        taskId = getIntent().getLongExtra(AlarmReceiver.EXTRA_TASK_ID, -1L);
        date = DateUtils.parseDate(getIntent().getStringExtra(AlarmReceiver.EXTRA_DATE));
        if (taskId <= 0 || date == null) {
            finish();
            return;
        }

        setContentView(R.layout.activity_alarm);
        ThemeManager.applySystemBars(this);

        TextView timeView = findViewById(R.id.alarm_time);
        LocalTime now = LocalTime.now();
        timeView.setText(now.format(java.time.format.DateTimeFormatter
                .ofPattern("h:mm", Locale.getDefault())));
        findViewById(R.id.alarm_hint).setVisibility(android.view.View.GONE);

        int snooze = AlarmSettings.getSnoozeMinutes(this);
        MaterialButton snoozeButton = findViewById(R.id.btn_alarm_snooze);
        snoozeButton.setText(getString(R.string.snooze_minutes, snooze));
        snoozeButton.setOnClickListener(view -> snooze(snooze));
        findViewById(R.id.btn_alarm_done).setOnClickListener(view -> markDone());
        findViewById(R.id.btn_alarm_dismiss).setOnClickListener(view -> dismiss());

        loadTask();
    }

    private void loadTask() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(this);
            TaskEntity task = database.taskDao().getByIdSync(taskId);
            CategoryEntity category = task == null ? null
                    : database.categoryDao().getByIdSync(task.categoryId);
            AppExecutors.getInstance().mainThread().post(() -> bindTask(task, category));
        });
    }

    private void bindTask(@Nullable TaskEntity task, @Nullable CategoryEntity category) {
        if (isFinishing() || task == null) {
            return;
        }
        TextView title = findViewById(R.id.alarm_task_title);
        title.setText(task.title);
        TextView categoryView = findViewById(R.id.alarm_category);
        if (category != null && category.name != null && !category.name.isEmpty()) {
            categoryView.setText(category.name);
            categoryView.setVisibility(android.view.View.VISIBLE);
        }
        if (AlarmSettings.isFullScreenEnabled(this)) {
            findViewById(R.id.alarm_hint).setVisibility(android.view.View.GONE);
        }
    }

    private void snooze(int minutes) {
        if (handled) {
            return;
        }
        handled = true;
        AlarmService.stop(this);
        AlarmScheduler.scheduleSnooze(this, taskId, date, minutes);
        finish();
    }

    private void dismiss() {
        if (handled) {
            return;
        }
        handled = true;
        AlarmService.stop(this);
        // Dismiss stops the sound but does not claim the task was completed.
        finish();
    }

    private void markDone() {
        if (handled) {
            return;
        }
        handled = true;
        AlarmService.stop(this);
        TaskRepository.getInstance(this).setStatus(taskId, date, TaskEntity.STATUS_DONE,
                new Callback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        finish();
                    }
                });
    }

    @Override
    public void onBackPressed() {
        // Back silences the alarm without claiming the task was done.
        handled = true;
        AlarmService.stop(this);
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (!handled) {
            AlarmService.stop(this);
        }
        super.onDestroy();
    }
}

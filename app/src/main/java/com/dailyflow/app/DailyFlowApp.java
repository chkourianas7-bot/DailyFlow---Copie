package com.dailyflow.app;

import android.app.Application;

import com.dailyflow.app.data.repository.CategoryRepository;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.reminders.NotificationHelper;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.utils.ThemeManager;

public class DailyFlowApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
        NotificationHelper.createChannel(this);
        CategoryRepository.getInstance(this).ensureDefaults();
        // A timer that crossed a reboot becomes INTERRUPTED before any UI reads it.
        TaskLifecycleRepository.getInstance(this).recoverInterruptedSessions(null);
        // Keeps reminders healthy after process death without waiting for a reboot.
        ReminderScheduler.rescheduleAll(this);
    }
}

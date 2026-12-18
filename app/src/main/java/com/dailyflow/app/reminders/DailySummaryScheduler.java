package com.dailyflow.app.reminders;

import android.content.Context;

import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.TimeUnit;

/**
 * Schedules the once-a-day summary at the user's default reminder time. A single
 * one-off job is re-armed by the worker after each run, which keeps the time of
 * day stable instead of drifting like a 24h periodic request.
 */
public final class DailySummaryScheduler {

    private static final String UNIQUE_WORK = "dailyflow_daily_summary";

    private DailySummaryScheduler() {
    }

    public static void schedule(Context context) {
        Context appContext = context.getApplicationContext();
        WorkManager manager = WorkManager.getInstance(appContext);
        manager.cancelUniqueWork(UNIQUE_WORK);
        if (!AlarmSettings.isDailySummaryEnabled(appContext)
                || !ThemeManager.notificationsEnabled(appContext)) {
            return;
        }
        LocalTime time = DateUtils.parseTime(ThemeManager.getDefaultReminderTime(appContext));
        if (time == null) {
            time = LocalTime.of(9, 0);
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().atTime(time);
        if (!next.isAfter(now.plusSeconds(30))) {
            next = LocalDate.now().plusDays(1).atTime(time);
        }
        long delay = Math.max(0L, Duration.between(now, next).toMillis());
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DailySummaryWorker.class)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build();
        manager.enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.REPLACE, request);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(UNIQUE_WORK);
    }
}

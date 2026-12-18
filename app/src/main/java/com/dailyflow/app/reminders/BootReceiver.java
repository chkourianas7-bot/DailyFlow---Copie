package com.dailyflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.dailyflow.app.data.repository.TaskLifecycleRepository;

/**
 * WorkManager persists jobs across reboots, but rescheduling after boot and app
 * updates also removes stale work and respects the current notification setting.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return;
        }
        PendingResult pendingResult = goAsync();
        Context appContext = context.getApplicationContext();
        DailySummaryScheduler.schedule(appContext);
        // Recovery is idempotent; running it here also covers process starts that do
        // not go through the Application object first.
        TaskLifecycleRepository.getInstance(appContext).recoverInterruptedSessions(
                changed -> ReminderScheduler.rescheduleAll(
                        appContext, pendingResult::finish));
    }
}

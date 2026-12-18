package com.dailyflow.app.reminders;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.ui.reminders.TaskQuickActionActivity;
import com.dailyflow.app.ui.tasks.TaskEditorActivity;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;

public final class NotificationHelper {

    public static final String CHANNEL_ID = "dailyflow_reminders";

    private NotificationHelper() {
    }

    public static void createChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.notification_channel_desc));
        channel.setShowBadge(true);
        manager.createNotificationChannel(channel);
    }

    public static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    public static int notificationId(long taskId) {
        return 1000 + (int) (taskId % 1_000_000);
    }

    public static void showTaskReminder(Context context, TaskEntity task, LocalDate date) {
        showTaskReminder(context, task, date, TaskEntity.STATUS_TODO);
    }

    /**
     * Builds the reminder action set for the occurrence's current lifecycle status.
     * Terminal occurrences are never re-notified.
     */
    public static void showTaskReminder(Context context, TaskEntity task, LocalDate date,
                                        String status) {
        if (!canPostNotifications(context)) {
            return;
        }
        if (TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)
                || TaskEntity.STATUS_CANCELLED.equals(status)) {
            return;
        }
        String channelId = SoundResolver.ensureNotificationChannel(context,
                AlarmSettings.notificationSoundOrDefault(context, task.notificationSound));

        int notificationId = notificationId(task.id);
        Intent openIntent = new Intent(context, TaskEditorActivity.class);
        openIntent.setData(taskUri(task.id, date, "open"));
        openIntent.putExtra(TaskEditorActivity.EXTRA_TASK_ID, task.id);
        if (date != null) {
            openIntent.putExtra(TaskEditorActivity.EXTRA_OCCURRENCE_DATE, date.toString());
        }
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String message = context.getString(R.string.reminder_notification_text, task.title);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setColor(ContextCompat.getColor(context, R.color.df_primary))
                .setContentTitle(context.getString(R.string.reminder_notification_title))
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);
        addStatusAction(builder, context, task, date, notificationId, status);

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException ignored) {
            // Permission can be revoked between the check and notify().
        }
    }

    public static void cancel(Context context, long taskId) {
        NotificationManagerCompat.from(context).cancel(notificationId(taskId));
    }

    private static void addStatusAction(NotificationCompat.Builder builder, Context context,
                                        TaskEntity task, LocalDate date, int notificationId,
                                        String status) {
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            builder.addAction(0, context.getString(R.string.pause_task),
                    directAction(context, task.id, date,
                            TaskNotificationActionReceiver.ACTION_PAUSE, notificationId + 10));
            builder.addAction(0, context.getString(R.string.complete_task),
                    directAction(context, task.id, date,
                            TaskNotificationActionReceiver.ACTION_COMPLETE, notificationId + 11));
            builder.addAction(0, context.getString(R.string.do_later_action),
                    chooserAction(context, task.id, date, status,
                            TaskQuickActionActivity.ACTION_DO_LATER, notificationId + 15));
        } else if (TaskEntity.STATUS_PAUSED.equals(status)) {
            builder.addAction(0, context.getString(R.string.resume_task),
                    directAction(context, task.id, date,
                            TaskNotificationActionReceiver.ACTION_RESUME, notificationId + 12));
            builder.addAction(0, context.getString(R.string.complete_task),
                    directAction(context, task.id, date,
                            TaskNotificationActionReceiver.ACTION_COMPLETE, notificationId + 13));
            builder.addAction(0, context.getString(R.string.do_later_action),
                    chooserAction(context, task.id, date, status,
                            TaskQuickActionActivity.ACTION_DO_LATER, notificationId + 16));
        } else {
            builder.addAction(0, context.getString(R.string.start_task),
                    directAction(context, task.id, date,
                            TaskNotificationActionReceiver.ACTION_START, notificationId + 14));
            builder.addAction(0, context.getString(R.string.do_later_action),
                    chooserAction(context, task.id, date, status,
                            TaskQuickActionActivity.ACTION_DO_LATER, notificationId + 17));
            builder.addAction(0, context.getString(R.string.stop_action),
                    chooserAction(context, task.id, date, status,
                            TaskQuickActionActivity.ACTION_STOP, notificationId + 18));
        }
    }

    private static PendingIntent chooserAction(Context context, long taskId, LocalDate date,
                                                String status, String choice, int requestCode) {
        Intent intent = new Intent(context, TaskQuickActionActivity.class);
        intent.setAction("com.dailyflow.app.action.QUICK_" + choice);
        // Chooser PendingIntents also need task, occurrence and choice in the URI so a
        // second occurrence can never reuse or overwrite the first one.
        intent.setData(taskUri(taskId, date, "quick-" + choice));
        intent.putExtra(TaskQuickActionActivity.EXTRA_TASK_ID, taskId);
        intent.putExtra(TaskQuickActionActivity.EXTRA_ACTION, choice);
        intent.putExtra(TaskQuickActionActivity.EXTRA_STATUS, status);
        if (date != null) {
            intent.putExtra(TaskQuickActionActivity.EXTRA_DATE, date.toString());
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent directAction(Context context, long taskId, LocalDate date,
                                              String action, int requestCode) {
        Intent intent = new Intent(context, TaskNotificationActionReceiver.class);
        intent.setAction(action);
        // PendingIntent identity ignores extras. Task, occurrence date and action must all
        // be part of the URI so two occurrences can never share one PendingIntent.
        intent.setData(taskUri(taskId, date, action));
        intent.putExtra(TaskNotificationActionReceiver.EXTRA_TASK_ID, taskId);
        if (date != null) {
            intent.putExtra(TaskNotificationActionReceiver.EXTRA_DATE, date.toString());
        }
        return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Uri taskUri(long taskId, LocalDate date, String action) {
        return new Uri.Builder()
                .scheme("dailyflow")
                .authority("reminder")
                .appendPath(String.valueOf(taskId))
                .appendPath(date == null ? "none" : date.toString())
                .appendPath(action)
                .build();
    }

    public static final int DAILY_SUMMARY_ID = 9_001;

    public static void showDailySummary(Context context, int done, int total) {
        if (!canPostNotifications(context)) {
            return;
        }
        createChannel(context);
        String message = done >= total
                ? context.getString(R.string.daily_summary_all_done, total)
                : context.getString(R.string.daily_summary_text, done, total, total - done);
        Intent openIntent = new Intent(context, com.dailyflow.app.ui.main.MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, DAILY_SUMMARY_ID, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setColor(ContextCompat.getColor(context, R.color.df_primary))
                .setContentTitle(context.getString(R.string.daily_summary_title))
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);
        try {
            NotificationManagerCompat.from(context).notify(DAILY_SUMMARY_ID, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    /**
     * Shown when an alarm rang for its full auto-stop window without being handled.
     * It intentionally uses no sound: the ringtone already played, this is a record.
     */
    public static void showMissedAlarm(Context context, long taskId, LocalDate date) {
        if (!canPostNotifications(context) || taskId <= 0 || date == null) {
            return;
        }
        int notificationId = notificationId(taskId);
        Intent openIntent = new Intent(context, com.dailyflow.app.ui.alarm.AlarmActivity.class);
        openIntent.setData(taskUri(taskId, date, "missed-open"));
        openIntent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        openIntent.putExtra(AlarmReceiver.EXTRA_DATE, date.toString());
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, notificationId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(
                context, SoundResolver.ensureAlarmChannel(context))
                .setSmallIcon(R.drawable.ic_notification_small)
                .setColor(ContextCompat.getColor(context, R.color.df_primary))
                .setContentTitle(context.getString(R.string.missed_alarm_title))
                .setContentText(context.getString(R.string.missed_alarm_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);
        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException ignored) {
        }
    }

    public static void cancelAll(Context context) {
        NotificationManagerCompat.from(context).cancelAll();
    }
}

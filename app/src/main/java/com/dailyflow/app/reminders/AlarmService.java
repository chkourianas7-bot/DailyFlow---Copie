package com.dailyflow.app.reminders;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.ui.alarm.AlarmActivity;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;

/**
 * Foreground service that rings an alarm. It owns the MediaPlayer and vibration so
 * both stop the moment the alarm is dismissed or snoozed.
 */
public class AlarmService extends Service {

    private static final String TAG = "AlarmService";
    private static final int NOTIFICATION_ID = 7_000;
    private static final long[] VIBRATE_PATTERN = {0, 700, 600};

    private MediaPlayer player;
    private Vibrator vibrator;
    private long taskId;
    private LocalDate date;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoStop = this::handleAutoStop;

    public static Intent startIntent(Context context, long taskId, LocalDate date) {
        Intent intent = new Intent(context, AlarmService.class);
        intent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        intent.putExtra(AlarmReceiver.EXTRA_DATE, date == null ? "" : date.toString());
        return intent;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        taskId = intent.getLongExtra(AlarmReceiver.EXTRA_TASK_ID, -1L);
        date = DateUtils.parseDate(intent.getStringExtra(AlarmReceiver.EXTRA_DATE));
        if (taskId <= 0 || date == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notification = buildNotification(getString(R.string.alarm_ringing));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity task = AppDatabase.getInstance(this).taskDao().getByIdSync(taskId);
            String title = task == null ? "" : task.title;
            AppExecutors.getInstance().mainThread().post(() -> {
                updateNotification(title);
                startPlayback(task);
            });
        });
        return START_NOT_STICKY;
    }

    private void startPlayback(@Nullable TaskEntity task) {
        stopPlayback();
        String key = task == null ? null
                : AlarmSettings.alarmSoundOrDefault(this, task.alarmSound);
        Uri sound = SoundResolver.alarmUri(this, key);
        if (sound == null && !SoundResolver.isSilent(key)) {
            sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        }
        if (sound != null && !playSound(sound) && SoundResolver.isCustom(key)) {
            // The picked file may have been deleted or its grant revoked.
            Uri fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (sound != fallback) {
                playSound(fallback);
            }
        }
        startVibration();
        scheduleAutoStop();
    }

    private boolean playSound(Uri sound) {
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(this, sound);
            player.setLooping(true);
            int volume = AlarmSettings.getAlarmVolumePercent(this);
            if (volume < 100) {
                float fraction = volume / 100f;
                player.setVolume(fraction, fraction);
            }
            player.setOnErrorListener((mp, what, extra) -> {
                Log.w(TAG, "Alarm sound failed: " + what + "/" + extra);
                stopSelf();
                return true;
            });
            player.prepare();
            player.start();
            return true;
        } catch (Exception exception) {
            Log.w(TAG, "Unable to play the chosen alarm sound", exception);
            stopPlayback();
            return false;
        }
    }

    private void scheduleAutoStop() {
        handler.removeCallbacks(autoStop);
        int minutes = AlarmSettings.getAutoStopMinutes(this);
        if (minutes > 0) {
            handler.postDelayed(autoStop, minutes * 60_000L);
        }
    }

    private void handleAutoStop() {
        NotificationHelper.showMissedAlarm(this, taskId, date);
        stopSelf();
    }

    private void startVibration() {
        if (!AlarmSettings.isVibrateEnabled(this)) {
            return;
        }
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATE_PATTERN, 0), attributes);
        } else {
            vibrator.vibrate(VIBRATE_PATTERN, 0);
        }
    }

    private Notification buildNotification(String message) {
        SoundResolver.ensureAlarmChannel(this);
        Intent openIntent = AlarmActivity.intent(this, taskId, date);
        openIntent.setData(NotificationHelper.taskUri(taskId, date, "alarm-open"));
        PendingIntent fullScreen = PendingIntent.getActivity(
                this, NOTIFICATION_ID, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent doneIntent = new Intent(this, AlarmActionReceiver.class);
        doneIntent.setAction(AlarmActionReceiver.ACTION_DONE);
        doneIntent.setData(NotificationHelper.taskUri(taskId, date, "alarm-done"));
        doneIntent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        doneIntent.putExtra(AlarmReceiver.EXTRA_DATE,
                date == null ? "" : date.toString());
        PendingIntent done = PendingIntent.getBroadcast(
                this, NOTIFICATION_ID + 1, doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent dismissIntent = new Intent(this, AlarmActionReceiver.class);
        dismissIntent.setAction(AlarmActionReceiver.ACTION_DISMISS);
        dismissIntent.setData(NotificationHelper.taskUri(taskId, date, "alarm-dismiss"));
        dismissIntent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        dismissIntent.putExtra(AlarmReceiver.EXTRA_DATE,
                date == null ? "" : date.toString());
        PendingIntent dismiss = PendingIntent.getBroadcast(
                this, NOTIFICATION_ID + 3, dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent snoozeIntent = new Intent(this, AlarmActionReceiver.class);
        snoozeIntent.setAction(AlarmActionReceiver.ACTION_SNOOZE);
        snoozeIntent.setData(NotificationHelper.taskUri(taskId, date, "alarm-snooze"));
        snoozeIntent.putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId);
        snoozeIntent.putExtra(AlarmReceiver.EXTRA_DATE,
                date == null ? "" : date.toString());
        PendingIntent snooze = PendingIntent.getBroadcast(
                this, NOTIFICATION_ID + 2, snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(
                this, SoundResolver.ALARM_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setColor(ContextCompat.getColor(this, R.color.df_primary))
                .setContentTitle(getString(R.string.alarm_notification_title))
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setOngoing(true)
                .setAutoCancel(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(fullScreen)
                .setFullScreenIntent(fullScreen, true)
                .addAction(0, getString(R.string.snooze_action), snooze)
                .addAction(0, getString(R.string.mark_done_action), done)
                .addAction(0, getString(R.string.dismiss_action), dismiss);
        return builder.build();
    }

    private void updateNotification(String title) {
        if (title == null || title.trim().isEmpty()) {
            return;
        }
        Notification notification = buildNotification(
                getString(R.string.reminder_notification_text, title));
        android.app.NotificationManager manager =
                (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, notification);
        }
    }

    private void stopPlayback() {
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            player.release();
            player = null;
        }
        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(autoStop);
        stopPlayback();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, AlarmService.class));
    }
}

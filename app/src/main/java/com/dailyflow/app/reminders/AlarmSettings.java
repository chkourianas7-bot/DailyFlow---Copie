package com.dailyflow.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import com.dailyflow.app.utils.ThemeManager;

/**
 * Alarm-specific preferences. Kept next to the existing theme/notification
 * preferences so a single SharedPreferences file holds all user settings.
 */
public final class AlarmSettings {

    private static final String KEY_DEFAULT_ALARM_SOUND = "default_alarm_sound";
    private static final String KEY_DEFAULT_NOTIFICATION_SOUND = "default_notification_sound";
    private static final String KEY_FULL_SCREEN = "alarm_full_screen";
    private static final String KEY_VIBRATE = "alarm_vibrate";
    private static final String KEY_SNOOZE_MINUTES = "alarm_snooze_minutes";
    private static final String KEY_ALARM_VOLUME = "alarm_volume";
    private static final String KEY_AUTO_STOP_MINUTES = "alarm_auto_stop_minutes";
    private static final String KEY_DAILY_SUMMARY = "daily_summary_enabled";

    public static final int DEFAULT_SNOOZE_MINUTES = 5;
    public static final int MIN_SNOOZE_MINUTES = 1;
    public static final int MAX_SNOOZE_MINUTES = 60;

    public static final int DEFAULT_AUTO_STOP_MINUTES = 1;
    /** 0 disables auto-stop. */
    public static final int MIN_AUTO_STOP_MINUTES = 0;
    public static final int MAX_AUTO_STOP_MINUTES = 60;

    private AlarmSettings() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(ThemeManager.PREFS, Context.MODE_PRIVATE);
    }

    public static String getDefaultAlarmSound(Context context) {
        return prefs(context).getString(KEY_DEFAULT_ALARM_SOUND,
                SoundResolver.SYSTEM_ALARM);
    }

    public static void setDefaultAlarmSound(Context context, String key) {
        prefs(context).edit().putString(KEY_DEFAULT_ALARM_SOUND, key).apply();
    }

    public static String getDefaultNotificationSound(Context context) {
        return prefs(context).getString(KEY_DEFAULT_NOTIFICATION_SOUND,
                SoundResolver.DEFAULT);
    }

    public static void setDefaultNotificationSound(Context context, String key) {
        prefs(context).edit().putString(KEY_DEFAULT_NOTIFICATION_SOUND, key).apply();
    }

    public static boolean isFullScreenEnabled(Context context) {
        return prefs(context).getBoolean(KEY_FULL_SCREEN, true);
    }

    public static void setFullScreenEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_FULL_SCREEN, enabled).apply();
    }

    public static boolean isVibrateEnabled(Context context) {
        return prefs(context).getBoolean(KEY_VIBRATE, true);
    }

    public static void setVibrateEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_VIBRATE, enabled).apply();
    }

    public static int getSnoozeMinutes(Context context) {
        int value = prefs(context).getInt(KEY_SNOOZE_MINUTES, DEFAULT_SNOOZE_MINUTES);
        return Math.max(MIN_SNOOZE_MINUTES, Math.min(MAX_SNOOZE_MINUTES, value));
    }

    public static void setSnoozeMinutes(Context context, int minutes) {
        int clamped = Math.max(MIN_SNOOZE_MINUTES, Math.min(MAX_SNOOZE_MINUTES, minutes));
        prefs(context).edit().putInt(KEY_SNOOZE_MINUTES, clamped).apply();
    }

    /** Alarm playback volume in percent (0-100). */    public static int getAlarmVolumePercent(Context context) {
        int value = prefs(context).getInt(KEY_ALARM_VOLUME, 100);
        return Math.max(0, Math.min(100, value));
    }

    public static void setAlarmVolumePercent(Context context, int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        prefs(context).edit().putInt(KEY_ALARM_VOLUME, clamped).apply();
    }

    /** Minutes before the ringing alarm stops itself; 0 means it rings until handled. */
    public static int getAutoStopMinutes(Context context) {
        int value = prefs(context).getInt(KEY_AUTO_STOP_MINUTES, DEFAULT_AUTO_STOP_MINUTES);
        return Math.max(MIN_AUTO_STOP_MINUTES, Math.min(MAX_AUTO_STOP_MINUTES, value));
    }

    public static void setAutoStopMinutes(Context context, int minutes) {
        int clamped = Math.max(MIN_AUTO_STOP_MINUTES, Math.min(MAX_AUTO_STOP_MINUTES, minutes));
        prefs(context).edit().putInt(KEY_AUTO_STOP_MINUTES, clamped).apply();
    }

    public static boolean isDailySummaryEnabled(Context context) {
        return prefs(context).getBoolean(KEY_DAILY_SUMMARY, false);
    }

    public static void setDailySummaryEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_DAILY_SUMMARY, enabled).apply();
    }

    /** Sound key used for a task, falling back to the user's default. */    public static String alarmSoundOrDefault(Context context, String taskSound) {
        return taskSound == null || taskSound.isEmpty()
                ? getDefaultAlarmSound(context) : taskSound;
    }

    public static String notificationSoundOrDefault(Context context, String taskSound) {
        return taskSound == null || taskSound.isEmpty()
                ? getDefaultNotificationSound(context) : taskSound;
    }
}

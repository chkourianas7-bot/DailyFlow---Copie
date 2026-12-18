package com.dailyflow.app.reminders;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.dailyflow.app.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Maps a stored sound key to something playable. A key is either one of the
 * built-in constants, "silent", or a persisted content:// URI the user picked.
 *
 * <p>Notification channels own their sound, so every distinct sound needs its own
 * channel id. Alarm playback uses MediaPlayer instead, so it can stop instantly.
 */
public final class SoundResolver {

    public static final String DEFAULT = "default";
    public static final String SILENT = "silent";
    public static final String SYSTEM_ALARM = "system_alarm";
    public static final String SYSTEM_RINGTONE = "system_ringtone";
    public static final String SYSTEM_NOTIFICATION = "system_notification";

    public static final String ALARM_CHANNEL_ID = "dailyflow_alarms";
    private static final String SILENT_CHANNEL_ID = "dailyflow_reminders_silent";
    private static final String CUSTOM_CHANNEL_PREFIX = "dailyflow_reminders_";

    private SoundResolver() {
    }

    public static boolean isCustom(String key) {
        return key != null && (key.startsWith("content://") || key.startsWith("file://"));
    }

    public static boolean isSilent(String key) {
        return SILENT.equals(key);
    }

    public static Uri alarmUri(Context context, String key) {
        if (SILENT.equals(key)) {
            return null;
        }
        if (isCustom(key)) {
            return Uri.parse(key);
        }
        switch (key == null ? SYSTEM_ALARM : key) {
            case SYSTEM_RINGTONE:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_RINGTONE);
            case SYSTEM_NOTIFICATION:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_NOTIFICATION);
            case SYSTEM_ALARM:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_ALARM);
            default:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_ALARM);
        }
    }

    public static Uri notificationUri(Context context, String key) {
        if (key == null || SILENT.equals(key)) {
            return null;
        }
        if (isCustom(key)) {
            return Uri.parse(key);
        }
        switch (key) {
            case SYSTEM_ALARM:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_ALARM);
            case SYSTEM_RINGTONE:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_RINGTONE);
            case SYSTEM_NOTIFICATION:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_NOTIFICATION);
            default:
                return android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_NOTIFICATION);
        }
    }

    public static String displayName(Context context, String key) {
        if (key == null || key.isEmpty() || DEFAULT.equals(key)) {
            return context.getString(R.string.sound_default);
        }
        switch (key) {
            case SILENT:
                return context.getString(R.string.sound_silent);
            case SYSTEM_ALARM:
                return context.getString(R.string.sound_system_alarm);
            case SYSTEM_RINGTONE:
                return context.getString(R.string.sound_system_ringtone);
            case SYSTEM_NOTIFICATION:
                return context.getString(R.string.sound_system_notification);
            default:
                return customDisplayName(context, Uri.parse(key));
        }
    }

    private static String customDisplayName(Context context, Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && !name.isEmpty()) {
                        return name;
                    }
                }
            }
        } catch (Exception ignored) {
            // The provider may be gone; fall through to a generic label.
        }
        String last = uri.getLastPathSegment();
        return last == null || last.isEmpty()
                ? context.getString(R.string.sound_custom) : last;
    }

    public static final class Choice {
        public final String key;
        public final String label;

        Choice(String key, String label) {
            this.key = key;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static List<Choice> alarmChoices(Context context) {
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice(SYSTEM_ALARM, context.getString(R.string.sound_system_alarm)));
        choices.add(new Choice(SYSTEM_RINGTONE,
                context.getString(R.string.sound_system_ringtone)));
        choices.add(new Choice(SYSTEM_NOTIFICATION,
                context.getString(R.string.sound_system_notification)));
        choices.add(new Choice(SILENT, context.getString(R.string.sound_silent)));
        return choices;
    }

    public static List<Choice> notificationChoices(Context context) {
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice(DEFAULT, context.getString(R.string.sound_default)));
        choices.add(new Choice(SYSTEM_NOTIFICATION,
                context.getString(R.string.sound_system_notification)));
        choices.add(new Choice(SYSTEM_ALARM, context.getString(R.string.sound_system_alarm)));
        choices.add(new Choice(SYSTEM_RINGTONE,
                context.getString(R.string.sound_system_ringtone)));
        choices.add(new Choice(SILENT, context.getString(R.string.sound_silent)));
        return choices;
    }

    /**
     * Creates (or finds) the notification channel for a sound and returns its id.
     * Channel sound is immutable after creation, which is why the id includes the key.
     */
    public static String ensureNotificationChannel(Context context, String key) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return NotificationHelper.CHANNEL_ID;
        }
        NotificationHelper.createChannel(context);

        String normalized = key == null ? DEFAULT : key;
        if (DEFAULT.equals(normalized) || normalized.isEmpty()) {
            return NotificationHelper.CHANNEL_ID;
        }
        if (SILENT.equals(normalized)) {
            NotificationChannel silent = new NotificationChannel(
                    SILENT_CHANNEL_ID,
                    context.getString(R.string.sound_silent),
                    NotificationManager.IMPORTANCE_LOW);
            silent.setDescription(context.getString(R.string.notification_channel_desc));
            silent.setSound(null, null);
            silent.enableVibration(false);
            manager.createNotificationChannel(silent);
            return SILENT_CHANNEL_ID;
        }

        String channelId = CUSTOM_CHANNEL_PREFIX + Math.abs(normalized.hashCode());
        Uri sound = notificationUri(context, normalized);
        NotificationChannel channel = new NotificationChannel(
                channelId,
                context.getString(R.string.notification_channel_name) + " · "
                        + displayName(context, normalized),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.notification_channel_desc));
        AudioAttributes attributes;
        try {
            attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            channel.setSound(sound, attributes);
        } catch (SecurityException ignored) {
            // The persisted URI grant may have been revoked; the channel keeps its default.
        }
        manager.createNotificationChannel(channel);
        return channelId;
    }

    /**
     * Deletes notification channels created for sounds the user no longer uses.
     * Channels cannot be edited once created, so stale ones otherwise accumulate.
     * The default, silent and alarm channels are always kept.
     */
    public static void cleanupChannels(Context context, java.util.Collection<String> activeKeys) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        java.util.Set<String> keep = new java.util.HashSet<>();
        keep.add(NotificationHelper.CHANNEL_ID);
        keep.add(ALARM_CHANNEL_ID);
        keep.add(SILENT_CHANNEL_ID);
        if (activeKeys != null) {
            for (String key : activeKeys) {
                if (key == null || key.isEmpty() || DEFAULT.equals(key) || SILENT.equals(key)) {
                    continue;
                }
                keep.add(CUSTOM_CHANNEL_PREFIX + Math.abs(key.hashCode()));
            }
        }
        try {
            for (NotificationChannel channel : manager.getNotificationChannels()) {
                String id = channel.getId();
                if (id != null && id.startsWith(CUSTOM_CHANNEL_PREFIX) && !keep.contains(id)) {
                    manager.deleteNotificationChannel(id);
                }
            }
        } catch (Exception ignored) {
            // Channel enumeration is best-effort; never let cleanup crash a screen.
        }
    }

    /** Creates the high-importance channel used by the foreground alarm service. */    public static String ensureAlarmChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            NotificationChannel channel = new NotificationChannel(
                    ALARM_CHANNEL_ID,
                    context.getString(R.string.alarm_channel_name),
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(context.getString(R.string.alarm_channel_desc));
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setBypassDnd(true);
            channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            manager.createNotificationChannel(channel);
        }
        return ALARM_CHANNEL_ID;
    }

    /**
     * Persists read access to a user-picked sound file so playback survives
     * reboots. Returns false when the grant cannot be persisted.
     */
    public static boolean persistReadPermission(Context context, Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme())) {
            return true;
        }
        try {
            context.getContentResolver().takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return true;
        } catch (SecurityException ignored) {
            return false;
        }
    }
}

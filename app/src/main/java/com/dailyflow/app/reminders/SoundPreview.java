package com.dailyflow.app.reminders;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

/**
 * Short, self-stopping preview used by the sound pickers. Playing an alarm for
 * five seconds lets the user recognise it without leaving audio running.
 */
public final class SoundPreview {

    public static final int PREVIEW_MILLIS = 5_000;

    private static MediaPlayer player;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Runnable STOP = SoundPreview::stop;

    private SoundPreview() {
    }

    /** kind is SoundResolver.TYPE_ALARM or TYPE_NOTIFICATION. */
    public static void play(Context context, String key, boolean alarm) {
        stop();
        Uri uri = alarm
                ? SoundResolver.alarmUri(context, key)
                : SoundResolver.notificationUri(context, key);
        if (uri == null) {
            return;
        }
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(alarm ? AudioAttributes.USAGE_ALARM
                            : AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(context, uri);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.prepare();
            mp.start();
            player = mp;
            HANDLER.postDelayed(STOP, PREVIEW_MILLIS);
        } catch (Exception ignored) {
            stop();
        }
    }

    public static void stop() {
        HANDLER.removeCallbacks(STOP);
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
    }
}

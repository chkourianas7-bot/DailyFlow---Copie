package com.dailyflow.app.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.dailyflow.app.R;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Persisted theme, notification and profile preferences. Theme is applied once in
 * Application.onCreate so every activity starts with the correct resources.
 */
public final class ThemeManager {

    public static final String PREFS = "dailyflow_prefs";
    public static final String KEY_THEME = "theme_mode";
    public static final String KEY_NAME = "display_name";
    public static final String KEY_NOTIFICATIONS = "notifications_enabled";
    public static final String KEY_DEFAULT_REMINDER = "default_reminder_time";
    public static final String KEY_PERMISSION_ASKED = "notification_permission_asked";

    public static final String MODE_SYSTEM = "system";
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";

    private ThemeManager() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getThemeMode(Context context) {
        return prefs(context).getString(KEY_THEME, MODE_SYSTEM);
    }

    public static void setThemeMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_THEME, mode).apply();
        AppCompatDelegate.setDefaultNightMode(toNightMode(mode));
    }

    public static void applySavedTheme(Context context) {
        AppCompatDelegate.setDefaultNightMode(toNightMode(getThemeMode(context)));
    }

    public static int toNightMode(String mode) {
        if (MODE_LIGHT.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (MODE_DARK.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    public static boolean isNight(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static String themeLabel(Context context) {
        String mode = getThemeMode(context);
        if (MODE_LIGHT.equals(mode)) {
            return context.getString(R.string.theme_light);
        }
        if (MODE_DARK.equals(mode)) {
            return context.getString(R.string.theme_dark);
        }
        return context.getString(R.string.theme_system);
    }

    /** Empty until the user chooses a name; there is no hardcoded default identity. */
    public static String getDisplayName(Context context) {
        String value = prefs(context).getString(KEY_NAME, null);
        return value == null ? "" : value.trim();
    }

    public static void setDisplayName(Context context, String name) {
        prefs(context).edit().putString(KEY_NAME, name == null ? "" : name.trim()).apply();
    }

    public static boolean notificationsEnabled(Context context) {
        return prefs(context).getBoolean(KEY_NOTIFICATIONS, true);
    }

    public static void setNotificationsEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply();
    }

    public static String getDefaultReminderTime(Context context) {
        String value = prefs(context).getString(KEY_DEFAULT_REMINDER, "09:00");
        return value == null || value.isEmpty() ? "09:00" : value;
    }

    public static void setDefaultReminderTime(Context context, String hhmm) {
        prefs(context).edit().putString(KEY_DEFAULT_REMINDER, hhmm).apply();
    }

    public static boolean hasAskedNotificationPermission(Context context) {
        return prefs(context).getBoolean(KEY_PERMISSION_ASKED, false);
    }

    public static void setAskedNotificationPermission(Context context, boolean asked) {
        prefs(context).edit().putBoolean(KEY_PERMISSION_ASKED, asked).apply();
    }

    /** Settings included in backups. Keys are stable across releases. */
    public static Map<String, String> exportSettings(Context context) {
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put("theme", getThemeMode(context));
        settings.put("displayName", getDisplayName(context));
        settings.put("notificationsEnabled", notificationsEnabled(context) ? "1" : "0");
        settings.put("defaultReminderTime", getDefaultReminderTime(context));
        return settings;
    }

    public static void importSettings(Context context, Map<String, String> settings) {
        if (settings == null) {
            return;
        }
        String theme = settings.get("theme");
        if (MODE_LIGHT.equals(theme) || MODE_DARK.equals(theme) || MODE_SYSTEM.equals(theme)) {
            setThemeMode(context, theme);
        }
        if (settings.containsKey("displayName")) {
            setDisplayName(context, settings.get("displayName"));
        }
        String notifications = settings.get("notificationsEnabled");
        if ("1".equals(notifications) || "0".equals(notifications)) {
            setNotificationsEnabled(context, "1".equals(notifications));
        }
        String reminder = settings.get("defaultReminderTime");
        if (DateUtils.parseTime(reminder) != null) {
            setDefaultReminderTime(context, reminder);
        }
    }

    /**
     * Keeps status/navigation bar icon contrast in sync with the active theme.
     */
    public static void applySystemBars(Activity activity) {
        WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), true);
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                activity.getWindow(), activity.getWindow().getDecorView());
        boolean night = isNight(activity);
        controller.setAppearanceLightStatusBars(!night);
        controller.setAppearanceLightNavigationBars(!night);
        activity.getWindow().setStatusBarColor(activity.getColor(R.color.df_background));
        activity.getWindow().setNavigationBarColor(activity.getColor(R.color.df_surface));
    }
}

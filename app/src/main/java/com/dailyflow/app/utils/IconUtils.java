package com.dailyflow.app.utils;

import android.graphics.Color;

import com.dailyflow.app.R;

import java.util.Locale;

public final class IconUtils {

    private IconUtils() {
    }

    public static int iconRes(String key) {
        if (key == null) {
            return R.drawable.ic_category;
        }
        switch (key.toLowerCase(Locale.ROOT)) {
            case "home":
                return R.drawable.ic_home;
            case "work":
                return R.drawable.ic_work;
            case "worship":
                return R.drawable.ic_worship;
            case "book":
                return R.drawable.ic_book;
            case "health":
                return R.drawable.ic_health;
            case "finance":
                return R.drawable.ic_finance;
            case "personal":
                return R.drawable.ic_personal;
            case "star":
                return R.drawable.ic_star;
            case "calendar":
                return R.drawable.ic_calendar;
            case "category":
            default:
                return R.drawable.ic_category;
        }
    }

    public static int parseColor(String value, int fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Color.parseColor(value);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    public static int withAlpha(int color, float alpha) {
        int alphaValue = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));
        return Color.argb(alphaValue, Color.red(color), Color.green(color), Color.blue(color));
    }
}

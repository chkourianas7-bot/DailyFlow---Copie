package com.dailyflow.app.utils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Central date/time formatting helpers. All persisted dates use ISO yyyy-MM-dd.
 */
public final class DateUtils {

    public static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.US);
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US);

    private DateUtils() {
    }

    public static LocalDate today() {
        return LocalDate.now();
    }

    public static String todayIso() {
        return today().format(ISO_DATE);
    }

    public static String nowIsoDateTime() {
        return java.time.LocalDateTime.now().format(DATE_TIME_FORMAT);
    }

    public static String toIsoDateTime(java.time.LocalDateTime dateTime) {
        return dateTime == null ? "" : dateTime.format(DATE_TIME_FORMAT);
    }

    public static String isoDateTimeFor(long epochMillis) {
        return toIsoDateTime(java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(epochMillis), java.time.ZoneId.systemDefault()));
    }

    public static String toIso(LocalDate date) {
        return date == null ? "" : date.format(ISO_DATE);
    }

    public static LocalDate parseDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value, ISO_DATE);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static LocalDate parseDateOr(String value, LocalDate fallback) {
        LocalDate parsed = parseDate(value);
        return parsed == null ? fallback : parsed;
    }

    public static LocalTime parseTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalTime.parse(value, TIME_FORMAT);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String formatTime(String hhmm) {
        LocalTime time = parseTime(hhmm);
        return time == null ? "" : time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()));
    }

    public static String formatFullDate(LocalDate date) {
        if (date == null) {
            return "";
        }
        return date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault()));
    }

    public static String formatMediumDate(LocalDate date) {
        if (date == null) {
            return "";
        }
        return date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()));
    }

    public static String formatMonthDay(LocalDate date) {
        if (date == null) {
            return "";
        }
        return date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
    }

    public static String formatMonthYear(YearMonth month) {
        return month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()));
    }

    public static String shortWeekday(DayOfWeek dayOfWeek) {
        return dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault());
    }

    public static String greetingForHour(int hour) {
        if (hour < 12) {
            return "Good morning";
        }
        if (hour < 18) {
            return "Good afternoon";
        }
        return "Good evening";
    }

    public static LocalDate startOfWeek(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static List<LocalDate> weekDays(LocalDate weekStart) {
        List<LocalDate> days = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            days.add(weekStart.plusDays(i));
        }
        return days;
    }

    public static List<LocalDate> monthDays(YearMonth month) {
        List<LocalDate> days = new ArrayList<>(month.lengthOfMonth());
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            days.add(month.atDay(day));
        }
        return days;
    }
}

package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.TaskEntity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * Pure recurrence rules. A recurring task is a definition; each scheduled date gets
 * its own completion record, so history is never rewritten by a rule change.
 */
public final class ScheduleEngine {

    public static final String RULE_NONE = "NONE";
    public static final String RULE_DAILY = "DAILY";
    public static final String RULE_WEEKDAYS = "WEEKDAYS";
    public static final String RULE_WEEKENDS = "WEEKENDS";
    public static final String RULE_WEEKLY = "WEEKLY";
    public static final String RULE_DAYS_PREFIX = "DAYS:";

    private ScheduleEngine() {
    }

    public static String normalizeRule(String rule) {
        if (rule == null || rule.trim().isEmpty()) {
            return RULE_NONE;
        }
        String normalized = rule.trim().toUpperCase(Locale.US);
        if (normalized.startsWith(RULE_DAYS_PREFIX)) {
            EnumSet<DayOfWeek> days = parseSpecificDays(normalized);
            return days.isEmpty() ? RULE_NONE : specificDaysRule(days);
        }
        switch (normalized) {
            case RULE_DAILY:
            case RULE_WEEKDAYS:
            case RULE_WEEKENDS:
            case RULE_WEEKLY:
                return normalized;
            default:
                return RULE_NONE;
        }
    }

    public static boolean isRecurring(TaskEntity task) {
        return task != null
                && TaskEntity.TYPE_RECURRING.equals(task.taskType)
                && !RULE_NONE.equals(normalizeRule(task.repeatRule));
    }

    public static boolean isScheduledOn(TaskEntity task, LocalDate date) {
        if (task == null || date == null || task.isArchived) {
            return false;
        }
        LocalDate start = DateUtils.parseDate(task.startDate);
        if (start == null || date.isBefore(start)) {
            return false;
        }
        if (isPausedOn(task, date)) {
            return false;
        }
        LocalDate due = DateUtils.parseDate(task.dueDate);
        if (due != null && date.isAfter(due)) {
            return false;
        }

        String rule = normalizeRule(task.repeatRule);
        if (!TaskEntity.TYPE_RECURRING.equals(task.taskType) || RULE_NONE.equals(rule)) {
            return date.equals(start);
        }

        switch (rule) {
            case RULE_DAILY:
                return true;
            case RULE_WEEKDAYS:
                return date.getDayOfWeek() != DayOfWeek.SATURDAY
                        && date.getDayOfWeek() != DayOfWeek.SUNDAY;
            case RULE_WEEKENDS:
                return date.getDayOfWeek() == DayOfWeek.SATURDAY
                        || date.getDayOfWeek() == DayOfWeek.SUNDAY;
            case RULE_WEEKLY:
                return date.getDayOfWeek() == start.getDayOfWeek();
            default:
                return rule.startsWith(RULE_DAYS_PREFIX)
                        && parseSpecificDays(rule).contains(date.getDayOfWeek());
        }
    }

    public static boolean isPausedOn(TaskEntity task, LocalDate date) {
        if (task == null || date == null || task.pausedUntil == null
                || task.pausedUntil.trim().isEmpty()) {
            return false;
        }
        LocalDate resume = DateUtils.parseDate(task.pausedUntil);
        return resume != null && date.isBefore(resume);
    }

    public static LocalDate latestScheduledDateBefore(TaskEntity task, LocalDate before,
                                                      int lookbackDays) {
        for (int i = 1; i <= lookbackDays; i++) {
            LocalDate candidate = before.minusDays(i);
            if (isScheduledOn(task, candidate)) {
                return candidate;
            }
        }
        return null;
    }

    public static LocalDate nextScheduledDate(TaskEntity task, LocalDate from, int lookaheadDays) {
        for (int i = 0; i <= lookaheadDays; i++) {
            LocalDate candidate = from.plusDays(i);
            if (isScheduledOn(task, candidate)) {
                return candidate;
            }
        }
        return null;
    }

    public static EnumSet<DayOfWeek> parseSpecificDays(String rule) {
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (rule == null || !rule.toUpperCase(Locale.US).startsWith(RULE_DAYS_PREFIX)) {
            return days;
        }
        String list = rule.substring(RULE_DAYS_PREFIX.length());
        for (String part : list.split(",")) {
            String value = part.trim().toUpperCase(Locale.US);
            if (value.isEmpty()) {
                continue;
            }
            try {
                days.add(DayOfWeek.valueOf(value));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed day names instead of losing the whole rule.
            }
        }
        return days;
    }

    public static String specificDaysRule(EnumSet<DayOfWeek> days) {
        if (days == null || days.isEmpty()) {
            return RULE_NONE;
        }
        List<String> names = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            if (days.contains(day)) {
                names.add(day.name());
            }
        }
        return RULE_DAYS_PREFIX + String.join(",", names);
    }
}

package com.dailyflow.app.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.data.entity.TaskEntity;

import java.time.LocalDate;

/**
 * Resolves which occurrence a task editor is looking at.
 *
 * <p>An occurrence-aware caller (Today, Tasks, a reminder) passes the exact date, so a
 * historical day must win over today. Only generic entry points fall back: recurring
 * tasks default to today, and one-time tasks default to their own start date.
 */
public final class OccurrenceDates {

    private OccurrenceDates() {
    }

    public static LocalDate forEditor(@Nullable LocalDate requested,
                                      @Nullable TaskEntity task,
                                      @NonNull LocalDate today) {
        if (requested != null) {
            return requested;
        }
        if (task == null) {
            return today;
        }
        if (task.isRecurring()) {
            return today;
        }
        return DateUtils.parseDateOr(task.startDate, today);
    }
}

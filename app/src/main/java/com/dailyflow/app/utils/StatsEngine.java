package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.DayProgress;
import com.dailyflow.app.data.model.StatsData;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Streaks, weekday performance, category breakdown and a heatmap, all derived from
 * the completions the user already has. Nothing here invents or estimates data.
 */
public final class StatsEngine {

    /** Longest window used for best-streak and heatmap scans. */
    public static final int STREAK_WINDOW_DAYS = 365;
    public static final int WEEKDAY_WINDOW_DAYS = 56;
    /** One year of weeks, aligned so the last column is the current week. */
    public static final int HEATMAP_WEEKS = 53;

    private StatsEngine() {
    }

    public static StatsData build(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                  List<TaskCompletionEntity> completions, LocalDate today) {
        StatsData stats = new StatsData();
        Map<Long, Map<String, TaskCompletionEntity>> index =
                ProgressCalculator.indexCompletions(completions);

        int[] heatmap = new int[HEATMAP_WEEKS * 7];
        // Align the last heatmap column with the current week (Mon..Sun).
        LocalDate currentWeekStart = DateUtils.startOfWeek(today);
        LocalDate heatmapStart = currentWeekStart.minusWeeks(HEATMAP_WEEKS - 1);

        int[] weekdayDone = new int[7];
        int[] weekdayTotal = new int[7];

        for (int i = 0; i < STREAK_WINDOW_DAYS; i++) {
            LocalDate date = today.minusDays(i);
            DayProgress progress = ProgressCalculator.buildDayProgress(tasks, index, date);
            if (i < WEEKDAY_WINDOW_DAYS && progress.total > 0) {
                int weekday = date.getDayOfWeek().getValue() - 1;
                weekdayDone[weekday] += progress.done;
                weekdayTotal[weekday] += progress.total;
            }
        }

        LocalDate heatmapEnd = heatmapStart.plusWeeks(HEATMAP_WEEKS).minusDays(1);
        for (int i = 0; i < heatmap.length; i++) {
            LocalDate date = heatmapStart.plusDays(i);
            if (date.isAfter(today) || date.isAfter(heatmapEnd)) {
                heatmap[i] = -1; // future cell, drawn subtly
                continue;
            }
            DayProgress progress = ProgressCalculator.buildDayProgress(tasks, index, date);
            heatmap[i] = progress.total == 0 ? -2 : progress.percent;
            if (progress.total > 0 && progress.done == progress.total) {
                stats.activeDays++;
            }
        }
        stats.heatmapPercent = heatmap;

        for (int i = 0; i < 7; i++) {
            stats.weekdayPercent[i] = ProgressCalculator.percent(
                    weekdayDone[i], weekdayTotal[i]);
        }

        stats.currentStreak = currentStreak(tasks, index, today);
        stats.bestStreak = bestStreak(tasks, index, today);

        LocalDate monthStart = today.minusDays(29);
        Map<Long, int[]> byCategory = new HashMap<>();
        Map<Long, CategoryEntity> categoryMap = new HashMap<>();
        int totalDone = 0;
        if (categories != null) {
            for (CategoryEntity category : categories) {
                categoryMap.put(category.id, category);
            }
        }
        for (int i = 0; i < 30; i++) {
            LocalDate date = monthStart.plusDays(i);
            DayProgress progress = ProgressCalculator.buildDayProgress(tasks, index, date);
            totalDone += progress.done;
            if (tasks == null) {
                continue;
            }
            for (TaskEntity task : tasks) {
                if (!ScheduleEngine.isScheduledOn(task, date)) {
                    continue;
                }
                String status = ProgressCalculator.statusFor(task, date, index);
                if (TaskEntity.STATUS_SKIPPED.equals(status)) {
                    continue;
                }
                int[] counts = byCategory.computeIfAbsent(task.categoryId,
                        key -> new int[2]);
                counts[1]++;
                if (TaskEntity.STATUS_DONE.equals(status)) {
                    counts[0]++;
                }
            }
        }
        stats.totalDone = totalDone;

        for (Map.Entry<Long, int[]> entry : byCategory.entrySet()) {
            CategoryEntity category = categoryMap.get(entry.getKey());
            if (category == null) {
                continue;
            }
            int done = entry.getValue()[0];
            int total = entry.getValue()[1];
            stats.categories.add(new StatsData.CategoryStat(category.name, category.color,
                    done, total, ProgressCalculator.percent(done, total)));
        }
        stats.categories.sort((first, second) -> Integer.compare(second.done, first.done));

        buildHabits(stats, tasks, index, categoryMap, today);
        buildTrend(stats, tasks, index, today);
        return stats;
    }

    private static void buildHabits(StatsData stats, List<TaskEntity> tasks,
                                    Map<Long, Map<String, TaskCompletionEntity>> index,
                                    Map<Long, CategoryEntity> categoryMap, LocalDate today) {
        if (tasks == null) {
            return;
        }
        LocalDate start = today.minusDays(29);
        for (TaskEntity task : tasks) {
            if (task.isArchived) {
                continue;
            }
            int done = 0;
            int total = 0;
            for (int i = 0; i < 30; i++) {
                LocalDate date = start.plusDays(i);
                if (!ScheduleEngine.isScheduledOn(task, date)) {
                    continue;
                }
                String status = ProgressCalculator.statusFor(task, date, index);
                if (TaskEntity.STATUS_SKIPPED.equals(status)) {
                    continue;
                }
                total++;
                if (TaskEntity.STATUS_DONE.equals(status)) {
                    done++;
                }
            }
            if (total == 0) {
                continue;
            }
            CategoryEntity category = categoryMap.get(task.categoryId);
            String color = category == null || category.color == null
                    ? "#258B55" : category.color;
            stats.habits.add(new StatsData.HabitStat(
                    task.id, task.title, color, done, total,
                    ProgressCalculator.percent(done, total),
                    habitCurrentStreak(task, index, today),
                    habitBestStreak(task, index, today)));
        }
        stats.habits.sort((first, second) -> {
            int byPercent = Integer.compare(second.percent, first.percent);
            if (byPercent != 0) {
                return byPercent;
            }
            return Integer.compare(second.currentStreak, first.currentStreak);
        });
    }

    private static int habitCurrentStreak(TaskEntity task,
                                          Map<Long, Map<String, TaskCompletionEntity>> index,
                                          LocalDate today) {
        int streak = 0;
        for (int i = 0; i < STREAK_WINDOW_DAYS; i++) {
            LocalDate date = today.minusDays(i);
            if (!ScheduleEngine.isScheduledOn(task, date)) {
                continue;
            }
            String status = ProgressCalculator.statusFor(task, date, index);
            if (TaskEntity.STATUS_SKIPPED.equals(status)) {
                continue;
            }
            if (TaskEntity.STATUS_DONE.equals(status)) {
                streak++;
            } else if (i == 0) {
                // Today is still open; keep yesterday's streak visible.
                continue;
            } else {
                break;
            }
        }
        return streak;
    }

    private static int habitBestStreak(TaskEntity task,
                                       Map<Long, Map<String, TaskCompletionEntity>> index,
                                       LocalDate today) {
        int best = 0;
        int run = 0;
        for (int i = STREAK_WINDOW_DAYS - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            if (!ScheduleEngine.isScheduledOn(task, date)) {
                continue;
            }
            String status = ProgressCalculator.statusFor(task, date, index);
            if (TaskEntity.STATUS_SKIPPED.equals(status)) {
                continue;
            }
            if (TaskEntity.STATUS_DONE.equals(status)) {
                run++;
                best = Math.max(best, run);
            } else {
                run = 0;
            }
        }
        return best;
    }

    private static void buildTrend(StatsData stats, List<TaskEntity> tasks,
                                   Map<Long, Map<String, TaskCompletionEntity>> index,
                                   LocalDate today) {
        int[] windows = {7, 30, 90};
        for (int p = 0; p < windows.length; p++) {
            int days = windows[p];
            int currentDone = 0;
            int currentTotal = 0;
            int previousDone = 0;
            int previousTotal = 0;
            for (int i = 0; i < days; i++) {
                DayProgress current = ProgressCalculator.buildDayProgress(
                        tasks, index, today.minusDays(i));
                currentDone += current.done;
                currentTotal += current.total;
                DayProgress previous = ProgressCalculator.buildDayProgress(
                        tasks, index, today.minusDays(days + i));
                previousDone += previous.done;
                previousTotal += previous.total;
            }
            stats.trendCurrent[p] = ProgressCalculator.percent(currentDone, currentTotal);
            stats.trendPrevious[p] = ProgressCalculator.percent(previousDone, previousTotal);
            stats.trendDelta[p] = stats.trendCurrent[p] - stats.trendPrevious[p];
        }

        for (int i = 89; i >= 0; i--) {
            stats.recentDays.add(ProgressCalculator.buildDayProgress(
                    tasks, index, today.minusDays(i)));
        }
    }

    /** Consecutive perfect days ending today (or yesterday when today is still open). */
    public static int currentStreak(List<TaskEntity> tasks,
                                    Map<Long, Map<String, TaskCompletionEntity>> index,
                                    LocalDate today) {
        int streak = 0;
        for (int i = 0; i < STREAK_WINDOW_DAYS; i++) {
            LocalDate date = today.minusDays(i);
            DayProgress progress = ProgressCalculator.buildDayProgress(tasks, index, date);
            if (progress.total == 0) {
                // No scheduled work is neutral: it neither extends nor breaks a streak.
                continue;
            }
            if (progress.done == progress.total) {
                streak++;
                continue;
            }
            if (i == 0) {
                // Today is not over yet; keep yesterday's streak visible.
                continue;
            }
            break;
        }
        return streak;
    }

    public static int bestStreak(List<TaskEntity> tasks,
                                 Map<Long, Map<String, TaskCompletionEntity>> index,
                                 LocalDate today) {
        int best = 0;
        int run = 0;
        for (int i = STREAK_WINDOW_DAYS - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            DayProgress progress = ProgressCalculator.buildDayProgress(tasks, index, date);
            if (progress.total == 0) {
                // Neutral days do not break a run of completed days.
                continue;
            }
            if (progress.done == progress.total) {
                run++;
                best = Math.max(best, run);
            } else {
                run = 0;
            }
        }
        return best;
    }

    /** Weekday labels in display order, Monday first. */
    public static String[] weekdayLabels() {
        DayOfWeek[] days = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY};
        String[] labels = new String[7];
        for (int i = 0; i < days.length; i++) {
            labels[i] = DateUtils.shortWeekday(days[i]);
        }
        return labels;
    }
}

package com.dailyflow.app.data.model;

import java.util.ArrayList;
import java.util.List;

/** Aggregated statistics built only from stored tasks and completion records. */
public class StatsData {

    public int currentStreak;
    public int bestStreak;
    public int activeDays;
    public int totalDone;
    /** Index 0 = Monday … 6 = Sunday. */
    public final int[] weekdayPercent = new int[7];
    /** Oldest to newest, seven entries per week. */
    public int[] heatmapPercent = new int[0];
    public final List<CategoryStat> categories = new ArrayList<>();
    /** Per-task ranking over the last 30 days. */
    public final List<HabitStat> habits = new ArrayList<>();
    /** Oldest to newest, the last 90 days for the trend chart. */
    public final List<DayProgress> recentDays = new ArrayList<>();
    /** Completion percent for the 7, 30 and 90 day windows. */
    public final int[] trendCurrent = new int[3];
    /** Completion percent for the immediately preceding equal window. */
    public final int[] trendPrevious = new int[3];
    /** trendCurrent - trendPrevious, in percentage points. */
    public final int[] trendDelta = new int[3];

    public static class CategoryStat {
        public final String name;
        public final String color;
        public final int done;
        public final int total;
        public final int percent;

        public CategoryStat(String name, String color, int done, int total, int percent) {
            this.name = name;
            this.color = color;
            this.done = done;
            this.total = total;
            this.percent = percent;
        }
    }

    public static class HabitStat {
        public final long taskId;
        public final String title;
        public final String color;
        public final int done;
        public final int total;
        public final int percent;
        public final int currentStreak;
        public final int bestStreak;

        public HabitStat(long taskId, String title, String color, int done, int total,
                         int percent, int currentStreak, int bestStreak) {
            this.taskId = taskId;
            this.title = title;
            this.color = color;
            this.done = done;
            this.total = total;
            this.percent = percent;
            this.currentStreak = currentStreak;
            this.bestStreak = bestStreak;
        }
    }
}

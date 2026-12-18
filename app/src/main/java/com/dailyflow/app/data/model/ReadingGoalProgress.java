package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.ReadingGoalEntity;

/** Current-period progress against one saved goal. */
public class ReadingGoalProgress {

    public final String period;
    public final int targetPages;
    public final int actualPages;
    public final int targetMinutes;
    public final int actualMinutes;

    public ReadingGoalProgress(String period, int targetPages, int actualPages,
                               int targetMinutes, int actualMinutes) {
        this.period = period;
        this.targetPages = targetPages;
        this.actualPages = actualPages;
        this.targetMinutes = targetMinutes;
        this.actualMinutes = actualMinutes;
    }

    public boolean hasPageTarget() {
        return targetPages > 0;
    }

    public boolean hasMinuteTarget() {
        return targetMinutes > 0;
    }

    public boolean hasAnyTarget() {
        return hasPageTarget() || hasMinuteTarget();
    }

    public int pagePercent() {
        return percent(actualPages, targetPages);
    }

    public int minutePercent() {
        return percent(actualMinutes, targetMinutes);
    }

    public boolean isPageGoalMet() {
        return hasPageTarget() && actualPages >= targetPages;
    }

    public boolean isMinuteGoalMet() {
        return hasMinuteTarget() && actualMinutes >= targetMinutes;
    }

    public static int percent(int actual, int target) {
        if (target <= 0) {
            return 0;
        }
        return Math.min(100, (int) Math.round(actual * 100.0 / target));
    }

    public static ReadingGoalProgress empty(String period) {
        return new ReadingGoalProgress(period, 0, 0, 0, 0);
    }

    public static ReadingGoalProgress of(ReadingGoalEntity goal, int actualPages,
                                         int actualMinutes) {
        if (goal == null) {
            return empty(null);
        }
        return new ReadingGoalProgress(goal.period, goal.targetPages, actualPages,
                goal.targetMinutes, actualMinutes);
    }
}

package com.dailyflow.app.data.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public class MonthStats {

    public final YearMonth month;
    public final int total;
    public final int done;
    public final int inProgress;
    public final int todo;
    public final int percent;
    public final List<DayProgress> days;
    public final DayProgress bestDay;
    public final List<DayProgress> weeklyDays;
    public final int weeklyDone;
    public final int weeklyTotal;
    public final int weeklyPercent;
    public final LocalDate weekStart;
    public final boolean currentWeek;

    public MonthStats(YearMonth month, int total, int done, int inProgress, int todo,
                      int percent, List<DayProgress> days, DayProgress bestDay,
                      List<DayProgress> weeklyDays, int weeklyDone, int weeklyTotal,
                      int weeklyPercent, LocalDate weekStart, boolean currentWeek) {
        this.month = month;
        this.total = total;
        this.done = done;
        this.inProgress = inProgress;
        this.todo = todo;
        this.percent = percent;
        this.days = days;
        this.bestDay = bestDay;
        this.weeklyDays = weeklyDays;
        this.weeklyDone = weeklyDone;
        this.weeklyTotal = weeklyTotal;
        this.weeklyPercent = weeklyPercent;
        this.weekStart = weekStart;
        this.currentWeek = currentWeek;
    }
}

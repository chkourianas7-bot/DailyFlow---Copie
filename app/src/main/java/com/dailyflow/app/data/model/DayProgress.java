package com.dailyflow.app.data.model;

import java.time.LocalDate;

/**
 * Aggregated completion state for one calendar day.
 */
public class DayProgress {

    public final LocalDate date;
    public final int total;
    public final int done;
    public final int inProgress;
    public final int todo;
    public final int percent;
    public final DayStatus status;

    public DayProgress(LocalDate date, int total, int done, int inProgress,
                       int todo, int percent, DayStatus status) {
        this.date = date;
        this.total = total;
        this.done = done;
        this.inProgress = inProgress;
        this.todo = todo;
        this.percent = percent;
        this.status = status;
    }
}

package com.dailyflow.app.data.model;

import java.time.LocalDate;

/** Aggregated pages and minutes for one calendar day. */
public class ReadingDayStat {

    public final LocalDate date;
    public final int pages;
    public final int minutes;
    public final int sessions;

    public ReadingDayStat(LocalDate date, int pages, int minutes, int sessions) {
        this.date = date;
        this.pages = pages;
        this.minutes = minutes;
        this.sessions = sessions;
    }

    public boolean isEmpty() {
        return sessions == 0;
    }
}

package com.dailyflow.app.data.model;

/** Filtered, real statistics derived from recorded reading sessions. */
public class ReadingSummary {

    public int todayPages;
    public int todayMinutes;
    public int weekPages;
    public int weekMinutes;
    public int monthPages;
    public int monthMinutes;
    public int yearPages;
    public int yearMinutes;

    public int totalPages;
    public int totalMinutes;
    public int totalSessions;
    public int avgPagesPerSession;
    public int avgMinutesPerSession;
    public int pagesPerHour;

    public int currentStreak;
    public int bestStreak;
    public int activeDays30;
    public int consistencyPercent;

    public int booksCompleted;
    public int booksReading;
    public int booksPlanned;
    public int booksPaused;

    public int totalBooks() {
        return booksCompleted + booksReading + booksPlanned + booksPaused;
    }
}

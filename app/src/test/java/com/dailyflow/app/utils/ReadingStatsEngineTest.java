package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.model.BookProgress;
import com.dailyflow.app.data.model.ReadingData;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The reading dashboard is only trustworthy if every number can be traced back
 * to a session, so these tests lock down the aggregation rules.
 */
public class ReadingStatsEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    private static ReadingSessionEntity session(long id, long bookId, String date,
                                                int start, int end, int minutes) {
        ReadingSessionEntity session = new ReadingSessionEntity();
        session.id = id;
        session.bookId = bookId;
        session.date = date;
        session.startPage = start;
        session.endPage = end;
        session.pagesRead = end - start;
        session.durationMinutes = minutes;
        return session;
    }

    private static ReadingBookEntity book(long id, String status) {
        ReadingBookEntity book = new ReadingBookEntity();
        book.id = id;
        book.title = "Book " + id;
        book.totalPages = 110;
        book.startPage = 10;
        book.status = status;
        return book;
    }

    private static List<ReadingSessionEntity> sampleSessions() {
        List<ReadingSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1, 1, "2026-05-20", 100, 110, 30));
        sessions.add(session(2, 1, "2026-05-19", 80, 100, 60));
        sessions.add(session(3, 1, "2026-05-18", 75, 80, 10));
        sessions.add(session(4, 2, "2026-04-30", 0, 15, 40));
        sessions.add(session(5, 3, "2025-12-01", 0, 7, 20));
        return sessions;
    }

    @Test
    public void summaryUsesOnlyRecordedSessions() {
        List<ReadingBookEntity> books = new ArrayList<>();
        books.add(book(1, ReadingBookEntity.STATUS_READING));
        books.add(book(2, ReadingBookEntity.STATUS_COMPLETED));
        books.add(book(3, ReadingBookEntity.STATUS_PLANNED));
        books.add(book(4, ReadingBookEntity.STATUS_PAUSED));

        ReadingData data = ReadingStatsEngine.build(books, sampleSessions(),
                new ArrayList<>(), TODAY);

        assertEquals(10, data.summary.todayPages);
        assertEquals(30, data.summary.todayMinutes);
        assertEquals(35, data.summary.weekPages);
        assertEquals(100, data.summary.weekMinutes);
        assertEquals(35, data.summary.monthPages);
        assertEquals(100, data.summary.monthMinutes);
        assertEquals(50, data.summary.yearPages);
        assertEquals(140, data.summary.yearMinutes);
        assertEquals(57, data.summary.totalPages);
        assertEquals(5, data.summary.totalSessions);
        assertEquals(11, data.summary.avgPagesPerSession);
        assertEquals(32, data.summary.avgMinutesPerSession);
        assertEquals(21, data.summary.pagesPerHour);
        assertEquals(3, data.summary.currentStreak);
        assertEquals(3, data.summary.bestStreak);
        assertEquals(4, data.summary.activeDays30);
        assertEquals(13, data.summary.consistencyPercent);
        assertEquals(1, data.summary.booksCompleted);
        assertEquals(1, data.summary.booksReading);
        assertEquals(1, data.summary.booksPlanned);
        assertEquals(1, data.summary.booksPaused);
        assertEquals(1, data.currentBook.id);
    }

    @Test
    public void emptyLibraryStaysAtZero() {
        ReadingData data = ReadingStatsEngine.build(new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), TODAY);

        assertEquals(0, data.summary.totalPages);
        assertEquals(0, data.summary.totalSessions);
        assertEquals(0, data.summary.pagesPerHour);
        assertEquals(0, data.summary.consistencyPercent);
        assertFalse(data.hasAnySessions);
        assertEquals(TODAY, data.last30Days.get(data.last30Days.size() - 1).date);
        assertEquals(0, data.last30Days.get(29).pages);
    }

    @Test
    public void streakKeepsYesterdaysRunWhenTodayIsStillOpen() {
        List<ReadingSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1, 1, "2026-05-19", 0, 10, 15));
        sessions.add(session(2, 1, "2026-05-18", 10, 20, 15));

        ReadingData data = ReadingStatsEngine.build(new ArrayList<>(), sessions,
                new ArrayList<>(), TODAY);

        assertEquals(2, data.summary.currentStreak);
        assertEquals(2, data.summary.bestStreak);

        ReadingData quiet = ReadingStatsEngine.build(new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>(), TODAY);
        assertEquals(0, quiet.summary.currentStreak);
    }

    @Test
    public void bookProgressIsDerivedFromSessionHistory() {
        ReadingBookEntity book = book(1, ReadingBookEntity.STATUS_READING);
        List<ReadingSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1, 1, "2026-05-18", 10, 30, 20));
        sessions.add(session(2, 1, "2026-05-19", 30, 60, 40));

        BookProgress progress = ReadingStatsEngine.bookProgress(book, sessions);

        assertEquals(60, progress.currentPage);
        assertEquals(50, progress.pagesRead);
        assertEquals(2, progress.sessionCount);
        assertEquals(50, progress.percent);
    }

    @Test
    public void unknownTotalPagesNeverFakesAPercentage() {
        ReadingBookEntity book = book(1, ReadingBookEntity.STATUS_READING);
        book.totalPages = 0;
        List<ReadingSessionEntity> sessions = new ArrayList<>();
        sessions.add(session(1, 1, "2026-05-18", 10, 60, 20));

        BookProgress progress = ReadingStatsEngine.bookProgress(book, sessions);

        assertEquals(60, progress.currentPage);
        assertEquals(50, progress.pagesRead);
        assertEquals(0, progress.percent);
    }

    @Test
    public void goalsCompareCurrentPeriodOnly() {
        List<ReadingGoalEntity> goals = new ArrayList<>();
        goals.add(goal(ReadingGoalEntity.PERIOD_DAILY, 10, 30));
        goals.add(goal(ReadingGoalEntity.PERIOD_WEEKLY, 30, 100));
        goals.add(goal(ReadingGoalEntity.PERIOD_MONTHLY, 40, 120));

        ReadingData data = ReadingStatsEngine.build(new ArrayList<>(), sampleSessions(),
                goals, TODAY);

        assertTrue(data.dailyGoal.hasAnyTarget());
        assertEquals(10, data.dailyGoal.actualPages);
        assertEquals(30, data.dailyGoal.actualMinutes);
        assertEquals(100, data.dailyGoal.pagePercent());
        assertEquals(100, data.dailyGoal.minutePercent());

        assertEquals(35, data.weeklyGoal.actualPages);
        assertEquals(100, data.weeklyGoal.actualMinutes);
        assertEquals(100, data.weeklyGoal.pagePercent());

        assertEquals(35, data.monthlyGoal.actualPages);
        assertEquals(100, data.monthlyGoal.actualMinutes);
        assertEquals(88, data.monthlyGoal.pagePercent());
    }

    @Test
    public void missingGoalReportsNoTarget() {
        ReadingData data = ReadingStatsEngine.build(new ArrayList<>(), sampleSessions(),
                new ArrayList<>(), TODAY);

        assertFalse(data.dailyGoal.hasAnyTarget());
        assertEquals(0, data.dailyGoal.pagePercent());
        assertFalse(data.weeklyGoal.hasAnyTarget());
        assertFalse(data.monthlyGoal.hasAnyTarget());
    }

    @Test
    public void heatmapUsesTheFiftyThreeWeekContract() {
        ReadingData data = ReadingStatsEngine.build(new ArrayList<>(), sampleSessions(),
                new ArrayList<>(), TODAY);

        assertEquals(53 * 7, data.heatmapPercent.length);
        assertEquals(LocalDate.of(2025, 5, 19), data.heatmapStart);

        int todayIndex = (int) java.time.temporal.ChronoUnit.DAYS.between(
                data.heatmapStart, TODAY);
        assertEquals(50, data.heatmapPercent[todayIndex]);
        assertEquals(100, data.heatmapPercent[todayIndex - 1]);
        assertEquals(25, data.heatmapPercent[todayIndex - 2]);
        assertEquals(-2, data.heatmapPercent[todayIndex - 3]);
        assertEquals(-1, data.heatmapPercent[todayIndex + 1]);
    }

    private static ReadingGoalEntity goal(String period, int pages, int minutes) {
        ReadingGoalEntity goal = new ReadingGoalEntity();
        goal.period = period;
        goal.targetPages = pages;
        goal.targetMinutes = minutes;
        return goal;
    }
}

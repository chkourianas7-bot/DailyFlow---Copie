package com.dailyflow.app.utils;

import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.model.BookProgress;
import com.dailyflow.app.data.model.ReadingData;
import com.dailyflow.app.data.model.ReadingDayStat;
import com.dailyflow.app.data.model.ReadingGoalProgress;
import com.dailyflow.app.data.model.ReadingSummary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure reading statistics derived from recorded sessions. Nothing is estimated:
 * every number comes from a session row, so the dashboard can never drift from
 * the history the user actually logged.
 */
public final class ReadingStatsEngine {

    public static final int HEATMAP_WEEKS = 53;
    private static final int STREAK_WINDOW_DAYS = 365;

    private ReadingStatsEngine() {
    }

    public static ReadingData build(List<ReadingBookEntity> books,
                                    List<ReadingSessionEntity> sessions,
                                    List<ReadingGoalEntity> goals,
                                    LocalDate today) {
        ReadingData data = new ReadingData();
        List<ReadingBookEntity> safeBooks = books == null
                ? Collections.emptyList() : books;
        List<ReadingSessionEntity> safeSessions = sessions == null
                ? Collections.emptyList() : sessions;

        data.books = safeBooks;
        data.sessions = safeSessions;
        data.hasAnySessions = !safeSessions.isEmpty();
        data.summary = buildSummary(safeBooks, safeSessions, today);

        List<ReadingSessionEntity> sorted = new ArrayList<>(safeSessions);
        sorted.sort((first, second) -> {
            if (!first.date.equals(second.date)) {
                return second.date.compareTo(first.date);
            }
            return Long.compare(second.id, first.id);
        });
        data.recentSessions = sorted.size() > 12
                ? new ArrayList<>(sorted.subList(0, 12)) : sorted;

        List<ReadingSessionEntity> todaySessions = new ArrayList<>();
        String todayIso = DateUtils.toIso(today);
        for (ReadingSessionEntity session : safeSessions) {
            if (todayIso.equals(session.date)) {
                todaySessions.add(session);
            }
        }
        data.todaySessions = todaySessions;

        Map<Long, List<ReadingSessionEntity>> byBook = new HashMap<>();
        for (ReadingSessionEntity session : safeSessions) {
            byBook.computeIfAbsent(session.bookId, key -> new ArrayList<>())
                    .add(session);
        }
        List<BookProgress> progress = new ArrayList<>();
        for (ReadingBookEntity book : safeBooks) {
            progress.add(bookProgress(book, byBook.get(book.id)));
        }
        data.bookProgress = progress;

        data.last30Days = buildLast30Days(safeSessions, today);
        data.heatmapPercent = buildHeatmap(safeSessions, today);
        data.heatmapStart = DateUtils.startOfWeek(today)
                .minusWeeks(HEATMAP_WEEKS - 1);

        for (ReadingBookEntity book : safeBooks) {
            if (ReadingBookEntity.STATUS_READING.equals(book.status)) {
                data.currentBook = book;
                break;
            }
        }
        if (data.currentBook == null) {
            for (ReadingBookEntity book : safeBooks) {
                if (ReadingBookEntity.STATUS_PLANNED.equals(book.status)) {
                    data.currentBook = book;
                    break;
                }
            }
        }

        ReadingGoalEntity daily = findGoal(goals, ReadingGoalEntity.PERIOD_DAILY);
        ReadingGoalEntity weekly = findGoal(goals, ReadingGoalEntity.PERIOD_WEEKLY);
        ReadingGoalEntity monthly = findGoal(goals, ReadingGoalEntity.PERIOD_MONTHLY);
        data.dailyGoal = goalProgress(daily, safeSessions, today, today);
        data.weeklyGoal = goalProgress(weekly, safeSessions,
                DateUtils.startOfWeek(today), today);
        data.monthlyGoal = goalProgress(monthly, safeSessions,
                today.withDayOfMonth(1), today);
        return data;
    }

    public static BookProgress bookProgress(ReadingBookEntity book,
                                            List<ReadingSessionEntity> sessions) {
        if (book == null) {
            return null;
        }
        int pagesRead = 0;
        int current = Math.max(0, book.startPage);
        int count = 0;
        if (sessions != null) {
            for (ReadingSessionEntity session : sessions) {
                pagesRead += Math.max(0, session.pagesRead);
                current = Math.max(current, session.endPage);
                count++;
            }
        }
        int span = book.totalPages > book.startPage
                ? book.totalPages - book.startPage : 0;
        int percent = span <= 0
                ? (book.totalPages > 0 && current >= book.totalPages ? 100 : 0)
                : clamp((int) Math.round((current - book.startPage) * 100.0 / span));
        return new BookProgress(book, Math.max(current, book.startPage),
                pagesRead, percent, count);
    }

    private static ReadingSummary buildSummary(List<ReadingBookEntity> books,
                                               List<ReadingSessionEntity> sessions,
                                               LocalDate today) {
        ReadingSummary summary = new ReadingSummary();
        Map<LocalDate, int[]> byDate = aggregate(sessions);
        LocalDate weekStart = DateUtils.startOfWeek(today);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate yearStart = today.withDayOfYear(1);

        for (Map.Entry<LocalDate, int[]> entry : byDate.entrySet()) {
            LocalDate date = entry.getKey();
            int[] value = entry.getValue();
            if (date.isAfter(today)) {
                continue;
            }
            summary.totalPages += value[0];
            summary.totalMinutes += value[1];
            if (date.equals(today)) {
                summary.todayPages += value[0];
                summary.todayMinutes += value[1];
            }
            if (!date.isBefore(weekStart)) {
                summary.weekPages += value[0];
                summary.weekMinutes += value[1];
            }
            if (!date.isBefore(monthStart)) {
                summary.monthPages += value[0];
                summary.monthMinutes += value[1];
            }
            if (!date.isBefore(yearStart)) {
                summary.yearPages += value[0];
                summary.yearMinutes += value[1];
            }
        }
        summary.totalSessions = sessions.size();
        if (!sessions.isEmpty()) {
            summary.avgPagesPerSession =
                    (int) Math.round(summary.totalPages * 1.0 / sessions.size());
            summary.avgMinutesPerSession =
                    (int) Math.round(summary.totalMinutes * 1.0 / sessions.size());
        }
        if (summary.totalMinutes > 0) {
            summary.pagesPerHour =
                    (int) Math.round(summary.totalPages * 60.0 / summary.totalMinutes);
        }

        int[] streaks = streaks(byDate, today);
        summary.currentStreak = streaks[0];
        summary.bestStreak = streaks[1];

        int activeDays = 0;
        for (int i = 0; i < 30; i++) {
            LocalDate date = today.minusDays(i);
            int[] value = byDate.get(date);
            if (value != null && value[0] > 0) {
                activeDays++;
            }
        }
        summary.activeDays30 = activeDays;
        summary.consistencyPercent = (int) Math.round(activeDays * 100.0 / 30);

        for (ReadingBookEntity book : books) {
            if (ReadingBookEntity.STATUS_COMPLETED.equals(book.status)) {
                summary.booksCompleted++;
            } else if (ReadingBookEntity.STATUS_READING.equals(book.status)) {
                summary.booksReading++;
            } else if (ReadingBookEntity.STATUS_PAUSED.equals(book.status)) {
                summary.booksPaused++;
            } else {
                summary.booksPlanned++;
            }
        }
        return summary;
    }

    private static List<ReadingDayStat> buildLast30Days(
            List<ReadingSessionEntity> sessions, LocalDate today) {
        Map<LocalDate, int[]> byDate = aggregate(sessions);
        List<ReadingDayStat> days = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int[] value = byDate.get(date);
            days.add(new ReadingDayStat(date,
                    value == null ? 0 : value[0],
                    value == null ? 0 : value[1],
                    value == null ? 0 : value[2]));
        }
        return days;
    }

    private static int[] buildHeatmap(List<ReadingSessionEntity> sessions,
                                      LocalDate today) {
        Map<LocalDate, int[]> byDate = aggregate(sessions);
        int[] values = new int[HEATMAP_WEEKS * 7];
        LocalDate start = DateUtils.startOfWeek(today)
                .minusWeeks(HEATMAP_WEEKS - 1);

        int max = 1;
        for (int i = 0; i < values.length; i++) {
            LocalDate date = start.plusDays(i);
            if (date.isAfter(today)) {
                values[i] = -1;
                continue;
            }
            int[] value = byDate.get(date);
            if (value == null || value[0] <= 0) {
                values[i] = -2;
                continue;
            }
            max = Math.max(max, value[0]);
        }
        for (int i = 0; i < values.length; i++) {
            LocalDate date = start.plusDays(i);
            if (date.isAfter(today)) {
                continue;
            }
            int[] value = byDate.get(date);
            if (value == null || value[0] <= 0) {
                continue;
            }
            // A recorded day is always visibly filled, even on a quiet week.
            values[i] = Math.max(18,
                    clamp((int) Math.round(value[0] * 100.0 / max)));
        }
        return values;
    }

    private static ReadingGoalProgress goalProgress(ReadingGoalEntity goal,
                                                    List<ReadingSessionEntity> sessions,
                                                    LocalDate start,
                                                    LocalDate end) {
        if (goal == null) {
            return ReadingGoalProgress.empty(null);
        }
        int pages = 0;
        int minutes = 0;
        for (ReadingSessionEntity session : sessions) {
            LocalDate date = DateUtils.parseDate(session.date);
            if (date == null || date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            pages += Math.max(0, session.pagesRead);
            minutes += Math.max(0, session.durationMinutes);
        }
        return ReadingGoalProgress.of(goal, pages, minutes);
    }

    private static ReadingGoalEntity findGoal(List<ReadingGoalEntity> goals,
                                              String period) {
        if (goals == null) {
            return null;
        }
        for (ReadingGoalEntity goal : goals) {
            if (period.equals(goal.period)) {
                return goal;
            }
        }
        return null;
    }

    /** Index 0 = current streak, index 1 = best streak inside the window. */
    private static int[] streaks(Map<LocalDate, int[]> byDate, LocalDate today) {
        int current = 0;
        boolean started = false;
        for (int i = 0; i < STREAK_WINDOW_DAYS; i++) {
            LocalDate date = today.minusDays(i);
            int[] value = byDate.get(date);
            boolean read = value != null && value[0] > 0;
            if (read) {
                started = true;
                current++;
            } else if (i == 0 && !started) {
                // Today is still open; keep yesterday's streak visible.
                continue;
            } else {
                break;
            }
        }

        int best = 0;
        int run = 0;
        for (int i = STREAK_WINDOW_DAYS - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int[] value = byDate.get(date);
            if (value != null && value[0] > 0) {
                run++;
                best = Math.max(best, run);
            } else {
                run = 0;
            }
        }
        return new int[]{current, best};
    }

    private static Map<LocalDate, int[]> aggregate(List<ReadingSessionEntity> sessions) {
        Map<LocalDate, int[]> byDate = new HashMap<>();
        for (ReadingSessionEntity session : sessions) {
            LocalDate date = DateUtils.parseDate(session.date);
            if (date == null) {
                continue;
            }
            int[] value = byDate.computeIfAbsent(date, key -> new int[3]);
            value[0] += Math.max(0, session.pagesRead);
            value[1] += Math.max(0, session.durationMinutes);
            value[2]++;
        }
        return byDate;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}

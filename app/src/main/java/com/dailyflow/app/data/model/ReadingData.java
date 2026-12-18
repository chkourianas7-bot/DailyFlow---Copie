package com.dailyflow.app.data.model;

import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;

import java.time.LocalDate;
import java.util.List;

/** One render pass of the whole reading module. */
public class ReadingData {

    public List<ReadingBookEntity> books = java.util.Collections.emptyList();
    public List<ReadingSessionEntity> sessions = java.util.Collections.emptyList();
    public List<ReadingSessionEntity> recentSessions = java.util.Collections.emptyList();
    public List<ReadingSessionEntity> todaySessions = java.util.Collections.emptyList();
    public List<BookProgress> bookProgress = java.util.Collections.emptyList();
    public List<ReadingDayStat> last30Days = java.util.Collections.emptyList();

    public ReadingSummary summary = new ReadingSummary();
    public ReadingGoalProgress dailyGoal = ReadingGoalProgress.empty("DAILY");
    public ReadingGoalProgress weeklyGoal = ReadingGoalProgress.empty("WEEKLY");
    public ReadingGoalProgress monthlyGoal = ReadingGoalProgress.empty("MONTHLY");

    public ReadingBookEntity currentBook;
    public int[] heatmapPercent = new int[0];
    public LocalDate heatmapStart = LocalDate.now();
    public boolean hasAnySessions;
}

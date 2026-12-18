package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.CategoryProgress;
import com.dailyflow.app.data.model.DayProgress;
import com.dailyflow.app.data.model.DayStatus;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.data.model.MonthStats;
import com.dailyflow.app.data.model.TaskFilter;
import com.dailyflow.app.data.model.TaskGroup;
import com.dailyflow.app.data.model.TaskWithCategory;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ProgressCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    private static CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "home",
                "2026-05-01T08:00:00");
        category.id = id;
        return category;
    }

    private static TaskEntity task(long id, long categoryId, String title, String type,
                                   String rule, String start, boolean favorite) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = categoryId;
        task.title = title;
        task.taskType = type;
        task.repeatRule = rule;
        task.startDate = start;
        task.isFavorite = favorite;
        task.createdAt = "2026-05-01T08:00:00";
        return task;
    }

    private static TaskCompletionEntity completion(long taskId, LocalDate date, String status) {
        return new TaskCompletionEntity(taskId, date.toString(), status, "");
    }

    @Test
    public void percentAndStatusHandleEmptyAndPartialDays() {
        assertEquals(0, ProgressCalculator.percent(0, 0));
        assertEquals(50, ProgressCalculator.percent(1, 2));
        assertEquals(67, ProgressCalculator.percent(2, 3));

        assertEquals(DayStatus.NEUTRAL, ProgressCalculator.dayStatus(0, 0));
        assertEquals(DayStatus.NONE, ProgressCalculator.dayStatus(3, 0));
        assertEquals(DayStatus.PARTIAL, ProgressCalculator.dayStatus(3, 1));
        assertEquals(DayStatus.COMPLETE, ProgressCalculator.dayStatus(3, 3));
    }

    @Test
    public void statusForUsesTheCompletionRecordOfThatDate() {
        TaskEntity task = task(1, 1, "Read", TaskEntity.TYPE_RECURRING,
                "DAILY", "2026-05-01", false);
        List<TaskCompletionEntity> completions = Arrays.asList(
                completion(1, TODAY.minusDays(1), TaskEntity.STATUS_DONE),
                completion(1, TODAY, TaskEntity.STATUS_IN_PROGRESS));
        Map<Long, Map<String, TaskCompletionEntity>> index =
                ProgressCalculator.indexCompletions(completions);

        assertEquals(TaskEntity.STATUS_DONE,
                ProgressCalculator.statusFor(task, TODAY.minusDays(1), index));
        assertEquals(TaskEntity.STATUS_IN_PROGRESS,
                ProgressCalculator.statusFor(task, TODAY, index));
        assertEquals(TaskEntity.STATUS_TODO,
                ProgressCalculator.statusFor(task, TODAY.plusDays(1), index));
    }

    @Test
    public void changingRecurrenceDoesNotRewritePastStatus() {
        TaskEntity task = task(1, 1, "Read", TaskEntity.TYPE_RECURRING,
                "DAILY", "2026-05-01", false);
        List<TaskCompletionEntity> completions = Collections.singletonList(
                completion(1, TODAY.minusDays(2), TaskEntity.STATUS_DONE));

        // History is keyed by date, so a rule change cannot erase the record.
        task.repeatRule = "WEEKENDS";
        Map<Long, Map<String, TaskCompletionEntity>> index =
                ProgressCalculator.indexCompletions(completions);
        assertEquals(TaskEntity.STATUS_DONE,
                ProgressCalculator.statusFor(task, TODAY.minusDays(2), index));
    }

    @Test
    public void homeDataCountsTodayAndFlagsOverdueTasks() {
        CategoryEntity home = category(1, "Home");
        CategoryEntity work = category(2, "Work");
        TaskEntity daily = task(1, 1, "Stretch", TaskEntity.TYPE_RECURRING,
                "DAILY", "2026-05-01", true);
        daily.reminderEnabled = true;
        daily.reminderTime = "07:30";
        TaskEntity overdue = task(2, 2, "Report", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-18", false);
        TaskEntity todayOnly = task(3, 2, "Email", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);

        List<TaskCompletionEntity> completions = Collections.singletonList(
                completion(1, TODAY, TaskEntity.STATUS_DONE));

        HomeData data = ProgressCalculator.buildHomeData(
                Arrays.asList(daily, overdue, todayOnly),
                Arrays.asList(home, work),
                completions,
                TODAY);

        assertEquals(2, data.total);
        assertEquals(1, data.done);
        assertEquals(1, data.todo);
        assertEquals(50, data.percent);
        assertEquals(3, data.tasks.size());
        assertEquals(1, data.reminders.size());
        assertEquals("Stretch", data.reminders.get(0).task.title);

        TaskWithCategory overdueItem = null;
        for (TaskWithCategory item : data.tasks) {
            if (item.task.id == 2) {
                overdueItem = item;
            }
        }
        assertNotNull(overdueItem);
        assertTrue(overdueItem.overdue);

        CategoryProgress homeProgress = data.categories.get(0);
        assertEquals(1, homeProgress.activeTasks);
        assertEquals(1, homeProgress.scheduledToday);
        assertEquals(1, homeProgress.done);
        assertEquals(100, homeProgress.percent);
    }

    @Test
    public void taskGroupsRespectFilterSearchAndFavorites() {
        CategoryEntity home = category(1, "Home");
        CategoryEntity work = category(2, "Work");
        TaskEntity first = task(1, 1, "Read Quran", TaskEntity.TYPE_RECURRING,
                "DAILY", "2026-05-01", true);
        TaskEntity second = task(2, 2, "Send report", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);
        TaskEntity third = task(3, 2, "Plan week", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-19", false);

        List<TaskCompletionEntity> completions = Collections.singletonList(
                completion(2, TODAY, TaskEntity.STATUS_DONE));

        List<TaskGroup> all = ProgressCalculator.buildTaskGroups(
                Arrays.asList(first, second, third),
                Arrays.asList(home, work),
                completions,
                TODAY,
                TaskFilter.ALL,
                "",
                false);
        assertEquals(2, all.size());
        assertEquals(1, all.get(0).tasks.size());
        assertEquals(2, all.get(1).tasks.size());
        // Completed tasks sort below open tasks inside a group.
        assertEquals(3, all.get(1).tasks.get(0).task.id);
        assertEquals(2, all.get(1).tasks.get(1).task.id);

        List<TaskGroup> done = ProgressCalculator.buildTaskGroups(
                Arrays.asList(first, second, third),
                Arrays.asList(home, work),
                completions,
                TODAY,
                TaskFilter.DONE,
                "",
                false);
        assertEquals(1, done.size());
        assertEquals(1, done.get(0).tasks.size());
        assertEquals("Send report", done.get(0).tasks.get(0).task.title);

        List<TaskGroup> search = ProgressCalculator.buildTaskGroups(
                Arrays.asList(first, second, third),
                Arrays.asList(home, work),
                completions,
                TODAY,
                TaskFilter.ALL,
                "quran",
                false);
        assertEquals(1, search.size());
        assertEquals("Read Quran", search.get(0).tasks.get(0).task.title);

        List<TaskGroup> favorites = ProgressCalculator.buildTaskGroups(
                Arrays.asList(first, second, third),
                Arrays.asList(home, work),
                completions,
                TODAY,
                TaskFilter.ALL,
                "",
                true);
        assertEquals(1, favorites.size());
        assertEquals(1, favorites.get(0).tasks.size());
    }

    @Test
    public void monthStatsAggregateDaysAndWeeklyWindow() {
        TaskEntity daily = task(1, 1, "Walk", TaskEntity.TYPE_RECURRING,
                "DAILY", "2026-05-01", false);
        List<TaskCompletionEntity> completions = new ArrayList<>();
        completions.add(completion(1, LocalDate.of(2026, 5, 4), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 5), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 6), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 7), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 8), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 9), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 10), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 18), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 19), TaskEntity.STATUS_DONE));
        completions.add(completion(1, LocalDate.of(2026, 5, 20), TaskEntity.STATUS_DONE));

        MonthStats stats = ProgressCalculator.buildMonthStats(
                Collections.singletonList(daily), completions,
                YearMonth.of(2026, 5), TODAY);

        assertEquals(31, stats.days.size());
        // Future days (21-31 May) are neutral and excluded from the totals.
        assertEquals(20, stats.total);
        assertEquals(10, stats.done);
        assertEquals(10, stats.todo);
        assertEquals(50, stats.percent);
        assertNotNull(stats.bestDay);
        assertEquals(LocalDate.of(2026, 5, 4), stats.bestDay.date);
        assertEquals(7, stats.weeklyDays.size());
        assertTrue(stats.currentWeek);
        assertEquals(3, stats.weeklyDone);
        assertEquals(3, stats.weeklyTotal);
        assertEquals(100, stats.weeklyPercent);
    }

    @Test
    public void emptyMonthHasNoBestDayAndZeroPercent() {
        MonthStats stats = ProgressCalculator.buildMonthStats(
                Collections.emptyList(), Collections.emptyList(),
                YearMonth.of(2026, 2), TODAY);

        assertEquals(28, stats.days.size());
        assertEquals(0, stats.total);
        assertEquals(0, stats.percent);
        assertNull(stats.bestDay);
    }

    @Test
    public void pausedCountsAsUnfinishedAndCancelledIsExcludedFromProgress() {
        TaskEntity paused = task(1, 1, "Paused", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);
        TaskEntity cancelled = task(2, 1, "Cancelled", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);
        List<TaskCompletionEntity> completions = Arrays.asList(
                completion(1, TODAY, TaskEntity.STATUS_PAUSED),
                completion(2, TODAY, TaskEntity.STATUS_CANCELLED));

        DayProgress progress = ProgressCalculator.buildDayProgress(
                Arrays.asList(paused, cancelled),
                ProgressCalculator.indexCompletions(completions),
                TODAY);

        assertEquals(1, progress.total);
        assertEquals(0, progress.done);
        assertEquals(0, progress.inProgress);
        assertEquals(1, progress.todo);
        assertEquals(0, progress.percent);
    }

    @Test
    public void cancelledAndSkippedAreNotOverdueOnHome() {
        CategoryEntity home = category(1, "Home");
        TaskEntity cancelled = task(1, 1, "Cancelled", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-18", false);
        TaskEntity skipped = task(2, 1, "Skipped", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-18", false);
        List<TaskCompletionEntity> completions = Arrays.asList(
                completion(1, LocalDate.of(2026, 5, 18), TaskEntity.STATUS_CANCELLED),
                completion(2, LocalDate.of(2026, 5, 18), TaskEntity.STATUS_SKIPPED));

        HomeData data = ProgressCalculator.buildHomeData(
                Arrays.asList(cancelled, skipped),
                Collections.singletonList(home),
                completions,
                TODAY);

        assertEquals(0, data.total);
        assertEquals(0, data.tasks.size());
    }

    @Test
    public void pausedFilterReturnsOnlyPausedOccurrences() {
        CategoryEntity home = category(1, "Home");
        TaskEntity paused = task(1, 1, "Paused task", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);
        TaskEntity todo = task(2, 1, "Todo task", TaskEntity.TYPE_ONE_TIME,
                "NONE", "2026-05-20", false);
        List<TaskCompletionEntity> completions = Collections.singletonList(
                completion(1, TODAY, TaskEntity.STATUS_PAUSED));

        List<TaskGroup> groups = ProgressCalculator.buildTaskGroups(
                Arrays.asList(paused, todo),
                Collections.singletonList(home),
                completions,
                TODAY,
                TaskFilter.PAUSED,
                "",
                false);

        assertEquals(1, groups.size());
        assertEquals(1, groups.get(0).tasks.size());
        assertEquals("Paused task", groups.get(0).tasks.get(0).task.title);
        assertEquals(TaskEntity.STATUS_PAUSED, groups.get(0).tasks.get(0).status);
    }
}

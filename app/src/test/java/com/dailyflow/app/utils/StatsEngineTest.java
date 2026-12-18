package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.StatsData;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class StatsEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20); // Wednesday

    private static CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "home", "");
        category.id = id;
        return category;
    }

    private static TaskEntity dailyTask(long id, long categoryId) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = categoryId;
        task.title = "Task " + id;
        task.taskType = TaskEntity.TYPE_RECURRING;
        task.repeatRule = ScheduleEngine.RULE_DAILY;
        task.startDate = "2026-01-01";
        task.status = TaskEntity.STATUS_TODO;
        return task;
    }

    private static TaskCompletionEntity done(long taskId, LocalDate date) {
        return new TaskCompletionEntity(taskId, date.toString(),
                TaskEntity.STATUS_DONE, date + "T09:00:00");
    }

    private static TaskEntity oneTimeTask(long id, long categoryId, LocalDate date) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = categoryId;
        task.title = "Task " + id;
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = ScheduleEngine.RULE_NONE;
        task.startDate = date.toString();
        task.status = TaskEntity.STATUS_TODO;
        return task;
    }

    @Test
    public void perfectDaysInARowFormACurrentStreak() {
        List<TaskEntity> tasks = Collections.singletonList(dailyTask(1, 1));
        List<TaskCompletionEntity> completions = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            completions.add(done(1, TODAY.minusDays(i)));
        }
        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        assertEquals(4, stats.currentStreak);
        assertEquals(4, stats.bestStreak);
    }

    @Test
    public void openTodayKeepsYesterdaysStreak() {
        List<TaskEntity> tasks = Collections.singletonList(dailyTask(1, 1));
        List<TaskCompletionEntity> completions = new ArrayList<>();
        completions.add(done(1, TODAY.minusDays(1)));
        completions.add(done(1, TODAY.minusDays(2)));

        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        assertEquals(2, stats.currentStreak);
    }

    @Test
    public void aMissedDayEndsTheCurrentStreak() {
        List<TaskEntity> tasks = Collections.singletonList(dailyTask(1, 1));
        List<TaskCompletionEntity> completions = new ArrayList<>();
        completions.add(done(1, TODAY));
        completions.add(done(1, TODAY.minusDays(2)));

        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        assertEquals(1, stats.currentStreak);
    }

    @Test
    public void weekdayPercentagesOnlyUseScheduledDays() {
        List<TaskEntity> tasks = Collections.singletonList(dailyTask(1, 1));
        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")),
                Collections.singletonList(done(1, TODAY)), TODAY);

        // Wednesday is index 2. With 8 Wednesdays in the 8-week window and one
        // completion, the weekday figure is 1/8 rounded to 13%.
        assertEquals(13, stats.weekdayPercent[2]);
        assertEquals(0, stats.weekdayPercent[3]);
    }

    @Test
    public void categoryBreakdownCountsDoneOverScheduled() {
        List<TaskEntity> tasks = new ArrayList<>();
        tasks.add(dailyTask(1, 1));
        tasks.add(dailyTask(2, 1));
        List<TaskCompletionEntity> completions = new ArrayList<>();
        completions.add(done(1, TODAY));

        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        assertEquals(1, stats.categories.size());
        StatsData.CategoryStat home = stats.categories.get(0);
        assertEquals("Home", home.name);
        assertTrue(home.done >= 1);
        assertTrue(home.total >= home.done);
        assertEquals(ProgressCalculator.percent(home.done, home.total), home.percent);
    }

    @Test
    public void heatmapHasAFullNumberOfWeeksAndNoFutureValues() {
        StatsData stats = StatsEngine.build(Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(), TODAY);

        assertEquals(StatsEngine.HEATMAP_WEEKS * 7, stats.heatmapPercent.length);
        assertEquals(-2, stats.heatmapPercent[0]); // no scheduled tasks
        assertEquals(0, stats.currentStreak);
        assertEquals(0, stats.bestStreak);
    }

    @Test
    public void noTasksProducesNoCategoryRows() {
        StatsData stats = StatsEngine.build(Collections.emptyList(),
                Collections.singletonList(category(1, "Home")),
                Collections.emptyList(), TODAY);
        assertTrue(stats.categories.isEmpty());
    }

    @Test
    public void daysWithNoScheduledTasksAreNeutralForStreaks() {
        List<TaskEntity> tasks = Arrays.asList(
                oneTimeTask(1, 1, TODAY.minusDays(3)),
                oneTimeTask(2, 1, TODAY.minusDays(1)));
        List<TaskCompletionEntity> completions = Arrays.asList(
                done(1, TODAY.minusDays(3)), done(2, TODAY.minusDays(1)));

        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        // The empty day between the two completions joins rather than breaks them.
        assertEquals(2, stats.currentStreak);
        assertEquals(2, stats.bestStreak);
    }

    @Test
    public void categoryBreakdownSkipsSkippedOccurrences() {
        List<TaskEntity> tasks = Arrays.asList(dailyTask(1, 1), dailyTask(2, 1));
        List<TaskCompletionEntity> completions = Arrays.asList(
                done(1, TODAY),
                new TaskCompletionEntity(2, TODAY.toString(),
                        TaskEntity.STATUS_SKIPPED, ""));

        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")), completions, TODAY);

        StatsData.CategoryStat home = stats.categories.get(0);
        // Two daily tasks over 30 days, minus the skipped row of the second task.
        assertEquals(1, home.done);
        assertEquals(59, home.total);
        assertEquals(2, home.percent);
    }

    @Test
    public void heatmapPlacesTodayInTheCurrentWeekColumn() {
        List<TaskEntity> tasks = Collections.singletonList(dailyTask(1, 1));
        StatsData stats = StatsEngine.build(tasks,
                Collections.singletonList(category(1, "Home")),
                Collections.singletonList(done(1, TODAY)), TODAY);

        int todayIndex = (StatsEngine.HEATMAP_WEEKS - 1) * 7
                + (TODAY.getDayOfWeek().getValue() - 1);
        assertEquals(100, stats.heatmapPercent[todayIndex]);
        assertEquals(-1, stats.heatmapPercent[todayIndex + 1]);
    }
}

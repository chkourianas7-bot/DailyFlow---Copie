package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.data.model.StatsData;
import com.dailyflow.app.data.model.TaskSection;
import com.dailyflow.app.data.model.TaskWithCategory;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Covers the phase-3 additions: skipping, pauses, priority, subtasks and sections. */
public class Phase3FeaturesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    private static CategoryEntity category(long id, String name) {
        CategoryEntity category = new CategoryEntity(name, "#258B55", "home",
                "2026-05-01T08:00:00");
        category.id = id;
        return category;
    }

    private static TaskEntity task(long id, String title, String time) {
        TaskEntity task = new TaskEntity();
        task.id = id;
        task.categoryId = 1;
        task.title = title;
        task.taskType = TaskEntity.TYPE_RECURRING;
        task.repeatRule = ScheduleEngine.RULE_DAILY;
        task.startDate = "2026-05-01";
        task.createdAt = "2026-05-01T08:00:00";
        task.reminderEnabled = time != null;
        task.reminderTime = time;
        return task;
    }

    private static TaskCompletionEntity completion(long taskId, String status) {
        return new TaskCompletionEntity(taskId, TODAY.toString(), status, "");
    }

    @Test
    public void skippedOccurrenceIsNeitherDoneNorMissed() {
        TaskEntity done = task(1, "Done", "09:00");
        TaskEntity skipped = task(2, "Skipped", "10:00");
        HomeData data = ProgressCalculator.buildHomeData(
                Arrays.asList(done, skipped),
                Collections.singletonList(category(1, "Home")),
                Arrays.asList(completion(1, TaskEntity.STATUS_DONE),
                        completion(2, TaskEntity.STATUS_SKIPPED)),
                TODAY);
        assertEquals(1, data.total);
        assertEquals(1, data.done);
        assertEquals(1, data.tasks.size());
        assertEquals("Done", data.tasks.get(0).task.title);
    }

    @Test
    public void pausedHabitIsNotScheduled() {
        TaskEntity paused = task(1, "Paused", "09:00");
        paused.pausedUntil = TODAY.plusDays(5).toString();
        assertFalse(ScheduleEngine.isScheduledOn(paused, TODAY));
        assertFalse(ScheduleEngine.isPausedOn(paused, TODAY.plusDays(6)));

        HomeData data = ProgressCalculator.buildHomeData(
                Collections.singletonList(paused),
                Collections.singletonList(category(1, "Home")),
                Collections.emptyList(), TODAY);
        assertEquals(0, data.total);
        assertTrue(data.tasks.isEmpty());
    }

    @Test
    public void highPrioritySortsBeforeNormalAndLow() {
        TaskEntity low = task(1, "Low", "09:00");
        low.priority = TaskEntity.PRIORITY_LOW;
        TaskEntity high = task(2, "High", "09:00");
        high.priority = TaskEntity.PRIORITY_HIGH;
        TaskEntity normal = task(3, "Normal", "09:00");
        normal.priority = TaskEntity.PRIORITY_NORMAL;

        HomeData data = ProgressCalculator.buildHomeData(
                Arrays.asList(low, high, normal),
                Collections.singletonList(category(1, "Home")),
                Collections.emptyList(), TODAY);
        assertEquals("High", data.tasks.get(0).task.title);
        assertEquals("Normal", data.tasks.get(1).task.title);
        assertEquals("Low", data.tasks.get(2).task.title);
        assertEquals("High", data.nextUp.task.title);
    }

    @Test
    public void sectionsGroupByTimeOfDay() {
        List<TaskEntity> tasks = Arrays.asList(
                task(1, "Breakfast", "08:00"),
                task(2, "Lunch", "13:00"),
                task(3, "Dinner", "19:00"),
                task(4, "Anytime", null));
        HomeData data = ProgressCalculator.buildHomeData(
                tasks, Collections.singletonList(category(1, "Home")),
                Collections.emptyList(), TODAY);

        List<String> labels = new ArrayList<>();
        for (TaskSection section : data.sections) {
            labels.add(section.label);
        }
        assertTrue(labels.contains("morning"));
        assertTrue(labels.contains("afternoon"));
        assertTrue(labels.contains("evening"));
        assertTrue(labels.contains("anytime"));
    }

    @Test
    public void subtaskProgressIsCounted() {
        TaskEntity parent = task(1, "Pack", "09:00");
        List<SubtaskEntity> subtasks = Arrays.asList(
                new SubtaskEntity(1, "Passport", true, 0),
                new SubtaskEntity(1, "Charger", false, 1));
        HomeData data = ProgressCalculator.buildHomeData(
                Collections.singletonList(parent),
                Collections.singletonList(category(1, "Home")),
                Collections.emptyList(), subtasks, TODAY);
        TaskWithCategory item = data.tasks.get(0);
        assertEquals(1, item.subtaskDone);
        assertEquals(2, item.subtaskTotal);
    }

    @Test
    public void statsBuildHabitRankingAndTrends() {
        TaskEntity habit = task(1, "Read", "21:00");
        List<TaskCompletionEntity> completions = Arrays.asList(
                new TaskCompletionEntity(1, TODAY.toString(), TaskEntity.STATUS_DONE, ""),
                new TaskCompletionEntity(1, TODAY.minusDays(1).toString(),
                        TaskEntity.STATUS_DONE, ""));
        StatsData stats = StatsEngine.build(
                Collections.singletonList(habit),
                Collections.singletonList(category(1, "Home")),
                completions, TODAY);

        assertEquals(1, stats.habits.size());
        StatsData.HabitStat stat = stats.habits.get(0);
        assertEquals("Read", stat.title);
        assertEquals(2, stat.currentStreak);
        assertEquals(2, stat.bestStreak);
        assertEquals(90, stats.recentDays.size());
        assertTrue(stats.trendCurrent[0] > stats.trendPrevious[0]);
    }
}

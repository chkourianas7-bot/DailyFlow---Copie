package com.dailyflow.app.utils;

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
import com.dailyflow.app.data.model.TaskSection;
import com.dailyflow.app.data.model.TaskWithCategory;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure aggregation logic for the dashboard, task groups and monthly calendar.
 * Keeping it free of Android types makes it straightforward to unit test.
 */
public final class ProgressCalculator {

    private ProgressCalculator() {
    }

    public static int percent(int done, int total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(done * 100.0 / total);
    }

    public static DayStatus dayStatus(int total, int done) {
        if (total <= 0) {
            return DayStatus.NEUTRAL;
        }
        if (done >= total) {
            return DayStatus.COMPLETE;
        }
        if (done > 0) {
            return DayStatus.PARTIAL;
        }
        return DayStatus.NONE;
    }

    public static Map<Long, Map<String, TaskCompletionEntity>> indexCompletions(
            List<TaskCompletionEntity> completions) {
        Map<Long, Map<String, TaskCompletionEntity>> index = new HashMap<>();
        if (completions == null) {
            return index;
        }
        for (TaskCompletionEntity completion : completions) {
            Map<String, TaskCompletionEntity> byDate =
                    index.computeIfAbsent(completion.taskId, key -> new HashMap<>());
            byDate.put(completion.date, completion);
        }
        return index;
    }

    public static String statusFor(TaskEntity task, LocalDate date,
                                   Map<Long, Map<String, TaskCompletionEntity>> index) {
        if (task == null || date == null) {
            return TaskEntity.STATUS_TODO;
        }
        Map<String, TaskCompletionEntity> byDate = index.get(task.id);
        if (byDate == null) {
            return TaskEntity.STATUS_TODO;
        }
        TaskCompletionEntity completion = byDate.get(date.toString());
        if (completion == null || completion.status == null) {
            return TaskEntity.STATUS_TODO;
        }
        return completion.status;
    }

    public static DayProgress buildDayProgress(List<TaskEntity> tasks,
                                               Map<Long, Map<String, TaskCompletionEntity>> index,
                                               LocalDate date) {
        int total = 0;
        int done = 0;
        int inProgress = 0;
        if (tasks != null) {
            for (TaskEntity task : tasks) {
                if (!ScheduleEngine.isScheduledOn(task, date)) {
                    continue;
                }
                String status = statusFor(task, date, index);
                if (TaskEntity.STATUS_SKIPPED.equals(status)
                        || TaskEntity.STATUS_CANCELLED.equals(status)) {
                    // Deliberately skipped or cancelled occurrences are neither done
                    // nor missed, and stay out of progress percentages.
                    continue;
                }
                total++;
                if (TaskEntity.STATUS_DONE.equals(status)) {
                    done++;
                } else if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
                    inProgress++;
                }
            }
        }
        int todo = Math.max(0, total - done - inProgress);
        return new DayProgress(date, total, done, inProgress, todo,
                percent(done, total), dayStatus(total, done));
    }

    public static HomeData buildHomeData(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                         List<TaskCompletionEntity> completions, LocalDate today) {
        return buildHomeData(tasks, categories, completions, null, today);
    }

    public static HomeData buildHomeData(List<TaskEntity> tasks, List<CategoryEntity> categories,
                                         List<TaskCompletionEntity> completions,
                                         List<com.dailyflow.app.data.entity.SubtaskEntity> subtasks,
                                         LocalDate today) {
        Map<Long, Map<String, TaskCompletionEntity>> index = indexCompletions(completions);
        Map<Long, int[]> subtaskProgress = new HashMap<>();
        if (subtasks != null) {
            for (com.dailyflow.app.data.entity.SubtaskEntity subtask : subtasks) {
                int[] counts = subtaskProgress.computeIfAbsent(subtask.taskId, key -> new int[2]);
                counts[1]++;
                if (subtask.isDone) {
                    counts[0]++;
                }
            }
        }
        Map<Long, CategoryEntity> categoryMap = mapCategories(categories);
        List<TaskWithCategory> items = new ArrayList<>();
        List<TaskWithCategory> reminders = new ArrayList<>();

        int total = 0;
        int done = 0;
        int inProgress = 0;
        Map<Long, Integer> scheduledTodayByCategory = new HashMap<>();
        Map<Long, Integer> doneTodayByCategory = new HashMap<>();
        Map<Long, Integer> activeByCategory = new HashMap<>();

        if (tasks != null) {
            for (TaskEntity task : tasks) {
                if (task.isArchived) {
                    continue;
                }
                activeByCategory.merge(task.categoryId, 1, Integer::sum);

                boolean scheduledToday = ScheduleEngine.isScheduledOn(task, today);
                if (scheduledToday) {
                    String status = statusFor(task, today, index);
                    if (TaskEntity.STATUS_SKIPPED.equals(status)
                            || TaskEntity.STATUS_CANCELLED.equals(status)) {
                        continue;
                    }
                    items.add(new TaskWithCategory(task, categoryFor(task, categoryMap), status,
                            today, false, true, done(task, subtaskProgress),
                            total(task, subtaskProgress)));
                    total++;
                    scheduledTodayByCategory.merge(task.categoryId, 1, Integer::sum);
                    if (TaskEntity.STATUS_DONE.equals(status)) {
                        done++;
                        doneTodayByCategory.merge(task.categoryId, 1, Integer::sum);
                    } else if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
                        inProgress++;
                    }
                    if (task.reminderEnabled && task.reminderTime != null
                            && !task.reminderTime.isEmpty()) {
                        reminders.add(new TaskWithCategory(task, categoryFor(task, categoryMap),
                                status, today, false, true, done(task, subtaskProgress),
                                total(task, subtaskProgress)));
                    }
                    continue;
                }

                LocalDate missed = ScheduleEngine.latestScheduledDateBefore(task, today, 7);
                if (missed != null) {
                    String status = statusFor(task, missed, index);
                    if (!TaskEntity.STATUS_DONE.equals(status)
                            && !TaskEntity.STATUS_SKIPPED.equals(status)
                            && !TaskEntity.STATUS_CANCELLED.equals(status)) {
                        items.add(new TaskWithCategory(task, categoryFor(task, categoryMap),
                                status, missed, true, false, done(task, subtaskProgress),
                                total(task, subtaskProgress)));
                    }
                }
            }
        }

        Collections.sort(items, homeTaskComparator());
        reminders.sort(Comparator.comparing(
                item -> item.task.reminderTime == null ? "" : item.task.reminderTime));

        List<TaskSection> sections = buildSections(items);
        TaskWithCategory nextUp = null;
        for (TaskWithCategory item : items) {
            if (!item.isDone()) {
                nextUp = item;
                break;
            }
        }

        List<CategoryProgress> categoryProgress = new ArrayList<>();
        if (categories != null) {
            for (CategoryEntity category : categories) {
                int scheduled = scheduledTodayByCategory.getOrDefault(category.id, 0);
                int categoryDone = doneTodayByCategory.getOrDefault(category.id, 0);
                categoryProgress.add(new CategoryProgress(
                        category,
                        activeByCategory.getOrDefault(category.id, 0),
                        scheduled,
                        categoryDone,
                        percent(categoryDone, scheduled)
                ));
            }
        }

        int todo = Math.max(0, total - done - inProgress);
        return new HomeData(total, done, inProgress, todo, percent(done, total),
                categoryProgress, items, reminders, sections, nextUp);
    }

    private static int done(TaskEntity task, Map<Long, int[]> progress) {
        int[] counts = progress.get(task.id);
        return counts == null ? 0 : counts[0];
    }

    private static int total(TaskEntity task, Map<Long, int[]> progress) {
        int[] counts = progress.get(task.id);
        return counts == null ? 0 : counts[1];
    }

    /** Splits today's ordered rows into Overdue / Morning / Afternoon / Evening / Anytime. */
    public static List<TaskSection> buildSections(List<TaskWithCategory> items) {
        List<TaskWithCategory> overdue = new ArrayList<>();
        List<TaskWithCategory> morning = new ArrayList<>();
        List<TaskWithCategory> afternoon = new ArrayList<>();
        List<TaskWithCategory> evening = new ArrayList<>();
        List<TaskWithCategory> anytime = new ArrayList<>();
        if (items != null) {
            for (TaskWithCategory item : items) {
                if (item.overdue) {
                    overdue.add(item);
                    continue;
                }
                String time = item.task.reminderTime;
                int hour = -1;
                if (time != null && time.matches("\\d{2}:\\d{2}")) {
                    hour = Integer.parseInt(time.substring(0, 2));
                }
                if (hour < 0) {
                    anytime.add(item);
                } else if (hour < 12) {
                    morning.add(item);
                } else if (hour < 17) {
                    afternoon.add(item);
                } else {
                    evening.add(item);
                }
            }
        }
        List<TaskSection> sections = new ArrayList<>();
        addSection(sections, "overdue", overdue);
        addSection(sections, "morning", morning);
        addSection(sections, "afternoon", afternoon);
        addSection(sections, "evening", evening);
        addSection(sections, "anytime", anytime);
        return sections;
    }

    private static void addSection(List<TaskSection> sections, String key,
                                   List<TaskWithCategory> items) {
        if (!items.isEmpty()) {
            sections.add(new TaskSection(key, items));
        }
    }

    public static List<TaskGroup> buildTaskGroups(List<TaskEntity> tasks,
                                                  List<CategoryEntity> categories,
                                                  List<TaskCompletionEntity> completions,
                                                  LocalDate today,
                                                  TaskFilter filter,
                                                  String query,
                                                  boolean favoritesOnly) {
        Map<Long, Map<String, TaskCompletionEntity>> index = indexCompletions(completions);
        Map<Long, CategoryEntity> categoryMap = mapCategories(categories);
        Map<Long, List<TaskWithCategory>> grouped = new LinkedHashMap<>();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        if (tasks != null) {
            for (TaskEntity task : tasks) {
                if (task.isArchived) {
                    continue;
                }
                boolean scheduledToday = ScheduleEngine.isScheduledOn(task, today);
                String status = scheduledToday
                        ? statusFor(task, today, index)
                        : (task.status == null ? TaskEntity.STATUS_TODO : task.status);
                CategoryEntity category = categoryFor(task, categoryMap);
                LocalDate actionDate = actionDate(task, today, scheduledToday);

                if (!matchesFilter(status, filter)) {
                    continue;
                }
                if (favoritesOnly && !task.isFavorite) {
                    continue;
                }
                if (!needle.isEmpty()) {
                    String haystack = (task.title + " " + task.description + " " + category.name)
                            .toLowerCase(Locale.ROOT);
                    if (!haystack.contains(needle)) {
                        continue;
                    }
                }

                TaskWithCategory item = new TaskWithCategory(task, category, status,
                        actionDate, false, scheduledToday);
                grouped.computeIfAbsent(task.categoryId, key -> new ArrayList<>()).add(item);
            }
        }

        List<TaskGroup> groups = new ArrayList<>();
        if (categories != null) {
            for (CategoryEntity category : categories) {
                List<TaskWithCategory> categoryTasks = grouped.remove(category.id);
                if (categoryTasks != null && !categoryTasks.isEmpty()) {
                    categoryTasks.sort(taskListComparator());
                    groups.add(new TaskGroup(category, categoryTasks));
                }
            }
        }
        // Defensive fallback for rows whose category was removed externally.
        for (Map.Entry<Long, List<TaskWithCategory>> entry : grouped.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            entry.getValue().sort(taskListComparator());
            CategoryEntity category = entry.getValue().get(0).category;
            groups.add(new TaskGroup(category, entry.getValue()));
        }
        return groups;
    }

    public static MonthStats buildMonthStats(List<TaskEntity> tasks,
                                             List<TaskCompletionEntity> completions,
                                             YearMonth month,
                                             LocalDate today) {
        Map<Long, Map<String, TaskCompletionEntity>> index = indexCompletions(completions);
        List<DayProgress> days = new ArrayList<>(month.lengthOfMonth());
        int total = 0;
        int done = 0;
        int inProgress = 0;
        int todo = 0;
        DayProgress bestDay = null;

        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            if (date.isAfter(today)) {
                // Days that have not happened yet are neutral and excluded from totals.
                days.add(new DayProgress(date, 0, 0, 0, 0, 0, DayStatus.NEUTRAL));
                continue;
            }
            DayProgress progress = buildDayProgress(tasks, index, date);
            days.add(progress);
            total += progress.total;
            done += progress.done;
            inProgress += progress.inProgress;
            todo += progress.todo;
            if (progress.total > 0 && (bestDay == null
                    || progress.percent > bestDay.percent
                    || (progress.percent == bestDay.percent && progress.done > bestDay.done))) {
                bestDay = progress;
            }
        }

        boolean currentWeek = month.equals(YearMonth.from(today));
        LocalDate weekStart = currentWeek
                ? DateUtils.startOfWeek(today)
                : DateUtils.startOfWeek(month.atDay(1));
        List<DayProgress> weeklyDays = new ArrayList<>(7);
        int weeklyDone = 0;
        int weeklyTotal = 0;
        for (LocalDate day : DateUtils.weekDays(weekStart)) {
            if (day.isAfter(today)) {
                weeklyDays.add(new DayProgress(day, 0, 0, 0, 0, 0, DayStatus.NEUTRAL));
                continue;
            }
            DayProgress progress = buildDayProgress(tasks, index, day);
            weeklyDays.add(progress);
            weeklyDone += progress.done;
            weeklyTotal += progress.total;
        }

        return new MonthStats(month, total, done, inProgress, todo, percent(done, total),
                days, bestDay, weeklyDays, weeklyDone, weeklyTotal,
                percent(weeklyDone, weeklyTotal), weekStart, currentWeek);
    }

    private static boolean matchesFilter(String status, TaskFilter filter) {
        if (filter == null || filter == TaskFilter.ALL) {
            return true;
        }
        switch (filter) {
            case TODO:
                return TaskEntity.STATUS_TODO.equals(status);
            case IN_PROGRESS:
                return TaskEntity.STATUS_IN_PROGRESS.equals(status);
            case PAUSED:
                return TaskEntity.STATUS_PAUSED.equals(status);
            case DONE:
                return TaskEntity.STATUS_DONE.equals(status);
            default:
                return true;
        }
    }

    private static LocalDate actionDate(TaskEntity task, LocalDate today, boolean scheduledToday) {
        if (scheduledToday || task.isRecurring()) {
            return today;
        }
        LocalDate start = DateUtils.parseDate(task.startDate);
        return start == null ? today : start;
    }

    private static Map<Long, CategoryEntity> mapCategories(List<CategoryEntity> categories) {
        Map<Long, CategoryEntity> map = new HashMap<>();
        if (categories != null) {
            for (CategoryEntity category : categories) {
                map.put(category.id, category);
            }
        }
        return map;
    }

    private static CategoryEntity categoryFor(TaskEntity task,
                                              Map<Long, CategoryEntity> categoryMap) {
        CategoryEntity category = categoryMap.get(task.categoryId);
        if (category != null) {
            return category;
        }
        CategoryEntity fallback = new CategoryEntity("Uncategorized", "#7C8580", "category", "");
        fallback.id = task.categoryId;
        return fallback;
    }

    private static Comparator<TaskWithCategory> homeTaskComparator() {
        return (first, second) -> {
            if (first.overdue != second.overdue) {
                return first.overdue ? -1 : 1;
            }
            if (first.overdue && second.overdue) {
                int byDate = first.displayDate.compareTo(second.displayDate);
                if (byDate != 0) {
                    return byDate;
                }
            }
            String firstTime = first.task.reminderTime == null ? "" : first.task.reminderTime;
            String secondTime = second.task.reminderTime == null ? "" : second.task.reminderTime;
            boolean firstHasTime = !firstTime.isEmpty();
            boolean secondHasTime = !secondTime.isEmpty();
            if (firstHasTime && secondHasTime) {
                int byTime = firstTime.compareTo(secondTime);
                if (byTime != 0) {
                    return byTime;
                }
            }
            if (firstHasTime != secondHasTime) {
                return firstHasTime ? -1 : 1;
            }
            int byPriority = Integer.compare(
                    priorityRank(second.task.priority), priorityRank(first.task.priority));
            if (byPriority != 0) {
                return byPriority;
            }
            if (first.task.isFavorite != second.task.isFavorite) {
                return first.task.isFavorite ? -1 : 1;
            }
            return first.task.title.compareToIgnoreCase(second.task.title);
        };
    }

    public static int priorityRank(String priority) {
        if (TaskEntity.PRIORITY_HIGH.equals(priority)) {
            return 3;
        }
        if (TaskEntity.PRIORITY_LOW.equals(priority)) {
            return 1;
        }
        return 2;
    }

    private static Comparator<TaskWithCategory> taskListComparator() {
        return (first, second) -> {
            boolean firstDone = TaskEntity.STATUS_DONE.equals(first.status);
            boolean secondDone = TaskEntity.STATUS_DONE.equals(second.status);
            if (firstDone != secondDone) {
                return firstDone ? 1 : -1;
            }
            if (first.task.isFavorite != second.task.isFavorite) {
                return first.task.isFavorite ? -1 : 1;
            }
            String firstTime = first.task.reminderTime == null ? "" : first.task.reminderTime;
            String secondTime = second.task.reminderTime == null ? "" : second.task.reminderTime;
            if (!firstTime.isEmpty() && !secondTime.isEmpty()) {
                int byTime = firstTime.compareTo(secondTime);
                if (byTime != 0) {
                    return byTime;
                }
            }
            if (!firstTime.isEmpty() != !secondTime.isEmpty()) {
                return firstTime.isEmpty() ? 1 : -1;
            }
            return first.task.title.compareToIgnoreCase(second.task.title);
        };
    }
}

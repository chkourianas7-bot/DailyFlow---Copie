package com.dailyflow.app.data.model;

import java.util.List;

/**
 * Everything the home dashboard needs for a single render pass.
 */
public class HomeData {

    public final int total;
    public final int done;
    public final int inProgress;
    public final int todo;
    public final int percent;
    public final List<CategoryProgress> categories;
    public final List<TaskWithCategory> tasks;
    public final List<TaskWithCategory> reminders;
    /** Today's rows split into time-of-day sections, overdue first. */
    public final List<TaskSection> sections;
    /** Next unfinished task for today, or null when nothing is left. */
    public final TaskWithCategory nextUp;

    public HomeData(int total, int done, int inProgress, int todo, int percent,
                    List<CategoryProgress> categories, List<TaskWithCategory> tasks,
                    List<TaskWithCategory> reminders) {
        this(total, done, inProgress, todo, percent, categories, tasks, reminders,
                java.util.Collections.emptyList(), null);
    }

    public HomeData(int total, int done, int inProgress, int todo, int percent,
                    List<CategoryProgress> categories, List<TaskWithCategory> tasks,
                    List<TaskWithCategory> reminders, List<TaskSection> sections,
                    TaskWithCategory nextUp) {
        this.total = total;
        this.done = done;
        this.inProgress = inProgress;
        this.todo = todo;
        this.percent = percent;
        this.categories = categories;
        this.tasks = tasks;
        this.reminders = reminders;
        this.sections = sections;
        this.nextUp = nextUp;
    }
}

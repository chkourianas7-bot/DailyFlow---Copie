package com.dailyflow.app.data.model;

import java.util.List;

/** A labelled block on the Today screen (Overdue, Morning, Afternoon, Evening, Anytime). */
public class TaskSection {

    public final String label;
    public final List<TaskWithCategory> tasks;

    public TaskSection(String label, List<TaskWithCategory> tasks) {
        this.label = label;
        this.tasks = tasks;
    }
}

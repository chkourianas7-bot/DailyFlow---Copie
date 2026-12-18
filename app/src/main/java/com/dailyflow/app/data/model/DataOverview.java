package com.dailyflow.app.data.model;

public class DataOverview {

    public final int tasks;
    public final int categories;
    public final int completions;
    public final int notes;

    public DataOverview(int tasks, int categories, int completions, int notes) {
        this.tasks = tasks;
        this.categories = categories;
        this.completions = completions;
        this.notes = notes;
    }
}

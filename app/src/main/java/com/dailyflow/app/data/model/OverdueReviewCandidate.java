package com.dailyflow.app.data.model;

import java.time.LocalDate;

/** One past occurrence that still needs an overdue decision. */
public final class OverdueReviewCandidate {

    public final long taskId;
    public final String taskTitle;
    public final long categoryId;
    public final LocalDate occurrenceDate;
    public final long daysOverdue;

    public OverdueReviewCandidate(long taskId, String taskTitle, long categoryId,
                                  LocalDate occurrenceDate, long daysOverdue) {
        this.taskId = taskId;
        this.taskTitle = taskTitle == null ? "" : taskTitle;
        this.categoryId = categoryId;
        this.occurrenceDate = occurrenceDate;
        this.daysOverdue = daysOverdue;
    }
}

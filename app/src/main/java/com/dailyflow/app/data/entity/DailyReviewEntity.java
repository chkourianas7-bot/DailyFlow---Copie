package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One optional daily review per date. Counts and tracked seconds are snapshots taken
 * when the review is saved, so later task edits never rewrite an old review.
 */
@Entity(
        tableName = "daily_reviews",
        indices = {@Index(value = {"date"}, unique = true)}
)
public class DailyReviewEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String date = "";

    public int completedCount;

    public int inProgressCount;

    public int postponedCount;

    public long trackedSeconds;

    @NonNull
    public String achievements = "";

    @NonNull
    public String unfinishedPriorities = "";

    @NonNull
    public String answerOne = "";

    @NonNull
    public String answerTwo = "";

    @NonNull
    public String answerThree = "";

    /** ISO local date-time. */
    @NonNull
    public String createdAt = "";

    /** ISO local date-time. */
    @NonNull
    public String updatedAt = "";

    public DailyReviewEntity() {
    }
}

package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One row per period. Both page and minute targets live together so the goals
 * screen can update either without creating duplicate rows.
 */
@Entity(
        tableName = "reading_goals",
        indices = @Index(value = "period", unique = true)
)
public class ReadingGoalEntity {

    public static final String PERIOD_DAILY = "DAILY";
    public static final String PERIOD_WEEKLY = "WEEKLY";
    public static final String PERIOD_MONTHLY = "MONTHLY";

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** DAILY, WEEKLY or MONTHLY. */
    @NonNull
    public String period = PERIOD_DAILY;

    public int targetPages;

    public int targetMinutes;

    @NonNull
    public String updatedAt = "";

    public ReadingGoalEntity() {
    }
}

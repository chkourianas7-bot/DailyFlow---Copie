package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One optional journal entry per calendar date.
 */
@Entity(
        tableName = "daily_notes",
        indices = {@Index(value = "date", unique = true)}
)
public class DailyNoteEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String date = "";

    @NonNull
    public String content = "";

    @NonNull
    public String updatedAt = "";

    public DailyNoteEntity() {
    }

    public DailyNoteEntity(@NonNull String date, @NonNull String content,
                           @NonNull String updatedAt) {
        this.date = date;
        this.content = content;
        this.updatedAt = updatedAt;
    }
}

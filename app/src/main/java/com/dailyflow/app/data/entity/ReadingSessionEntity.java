package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One reading session. Pages read is stored so historical statistics stay stable
 * even if a book's total page count is edited later.
 */
@Entity(
        tableName = "reading_sessions",
        foreignKeys = @ForeignKey(
                entity = ReadingBookEntity.class,
                parentColumns = "id",
                childColumns = "bookId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("bookId"),
                @Index("date")
        }
)
public class ReadingSessionEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long bookId;

    /** ISO yyyy-MM-dd. */
    @NonNull
    public String date = "";

    public int startPage;

    public int endPage;

    /** Always endPage - startPage; cached for fast statistics. */
    public int pagesRead;

    public int durationMinutes;

    @NonNull
    public String notes = "";

    @NonNull
    public String createdAt = "";
}

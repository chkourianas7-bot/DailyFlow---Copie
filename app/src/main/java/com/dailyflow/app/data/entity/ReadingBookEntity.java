package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A book in the reading library. The current page is intentionally not stored here:
 * it is derived from the session history plus the starting page, so progress can
 * never drift away from the sessions the user recorded.
 */
@Entity(
        tableName = "reading_books",
        indices = {
                @Index("status"),
                @Index("title")
        }
)
public class ReadingBookEntity {

    public static final String STATUS_PLANNED = "PLANNED";
    public static final String STATUS_READING = "READING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_PAUSED = "PAUSED";

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String title = "";

    @NonNull
    public String author = "";

    /** Free-text shelf, for example Fiction, Self-growth, Biography. */
    @NonNull
    public String category = "";

    /** Persisted content:// URI for an optional cover image; empty = generated cover. */
    @NonNull
    public String coverUri = "";

    /** 0 means the total is unknown; progress then shows pages read only. */
    public int totalPages;

    /** Page the reader was on when the book was added. Serves as the baseline. */
    public int startPage;

    /** PLANNED, READING, COMPLETED or PAUSED. */
    @NonNull
    public String status = STATUS_PLANNED;

    @NonNull
    public String createdAt = "";

    @NonNull
    public String updatedAt = "";

    public ReadingBookEntity() {
    }

    public boolean isActive() {
        return STATUS_READING.equals(status);
    }
}

package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A note attached to a book, optionally pinned to a page number.
 */
@Entity(
        tableName = "reading_notes",
        foreignKeys = @ForeignKey(
                entity = ReadingBookEntity.class,
                parentColumns = "id",
                childColumns = "bookId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {
                @Index("bookId"),
                @Index("pageNumber")
        }
)
public class ReadingNoteEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long bookId;

    /** 0 means the note is not tied to a specific page. */
    public int pageNumber;

    @NonNull
    public String content = "";

    @NonNull
    public String createdAt = "";

    @NonNull
    public String updatedAt = "";
}

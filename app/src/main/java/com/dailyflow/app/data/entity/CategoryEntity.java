package com.dailyflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * A user-defined bucket for tasks (Home, Work / School, Worship / Ibadah, ...).
 */
@Entity(tableName = "categories")
public class CategoryEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String name = "";

    /** Hex color string, for example "#9671C8". */
    @NonNull
    public String color = "#258B55";

    /** Icon key resolved by IconUtils (home, work, worship, book, ...). */
    @NonNull
    public String icon = "category";

    @NonNull
    public String createdAt = "";

    public CategoryEntity() {
    }

    public CategoryEntity(@NonNull String name, @NonNull String color,
                          @NonNull String icon, @NonNull String createdAt) {
        this.name = name;
        this.color = color;
        this.icon = icon;
        this.createdAt = createdAt;
    }
}

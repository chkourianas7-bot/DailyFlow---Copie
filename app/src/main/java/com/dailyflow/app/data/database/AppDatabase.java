package com.dailyflow.app.data.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.dailyflow.app.data.dao.CategoryDao;
import com.dailyflow.app.data.dao.DailyNoteDao;
import com.dailyflow.app.data.dao.DailyReviewDao;
import com.dailyflow.app.data.dao.ReadingBookDao;
import com.dailyflow.app.data.dao.ReadingGoalDao;
import com.dailyflow.app.data.dao.ReadingNoteDao;
import com.dailyflow.app.data.dao.ReadingSessionDao;
import com.dailyflow.app.data.dao.SubtaskDao;
import com.dailyflow.app.data.dao.TaskActivityEventDao;
import com.dailyflow.app.data.dao.TaskCompletionDao;
import com.dailyflow.app.data.dao.TaskDao;
import com.dailyflow.app.data.dao.TaskNoteDao;
import com.dailyflow.app.data.dao.TaskOverdueReviewDao;
import com.dailyflow.app.data.dao.TaskPostponementDao;
import com.dailyflow.app.data.dao.TaskReminderDao;
import com.dailyflow.app.data.dao.TaskGroupDao;
import com.dailyflow.app.data.dao.TaskTimeSessionDao;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.DailyReviewEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;

@Database(
        entities = {
                CategoryEntity.class,
                TaskEntity.class,
                TaskCompletionEntity.class,
                DailyNoteEntity.class,
                SubtaskEntity.class,
                ReadingBookEntity.class,
                ReadingSessionEntity.class,
                ReadingNoteEntity.class,
                ReadingGoalEntity.class,
                TaskTimeSessionEntity.class,
                TaskActivityEventEntity.class,
                TaskNoteEntity.class,
                TaskPostponementEntity.class,
                TaskReminderEntity.class,
                TaskOverdueReviewEntity.class,
                DailyReviewEntity.class,
                TaskGroupEntity.class
        },
        version = 6,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "dailyflow.db";

    private static volatile AppDatabase instance;

    public abstract CategoryDao categoryDao();

    public abstract TaskDao taskDao();

    public abstract TaskGroupDao taskGroupDao();

    public abstract TaskCompletionDao completionDao();

    public abstract DailyNoteDao noteDao();

    public abstract SubtaskDao subtaskDao();

    public abstract ReadingBookDao readingBookDao();

    public abstract ReadingSessionDao readingSessionDao();

    public abstract ReadingNoteDao readingNoteDao();

    public abstract ReadingGoalDao readingGoalDao();

    public abstract TaskTimeSessionDao taskTimeSessionDao();

    public abstract TaskActivityEventDao taskActivityEventDao();

    public abstract TaskNoteDao taskNoteDao();

    public abstract TaskPostponementDao taskPostponementDao();

    public abstract TaskReminderDao taskReminderDao();

    public abstract TaskOverdueReviewDao taskOverdueReviewDao();

    public abstract DailyReviewDao dailyReviewDao();

    public static AppDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME)
                            .addMigrations(DatabaseMigrations.ALL)
                            .build();
                }
            }
        }
        return instance;
    }
}

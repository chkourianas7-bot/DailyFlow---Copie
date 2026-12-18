package com.dailyflow.app.data.backup;

import android.content.Context;

import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Reads and writes full-device backups. Parsing happens off the main thread and
 * validation finishes before the single replace transaction starts.
 */
public final class BackupRepository {

    private static volatile BackupRepository instance;

    private final AppDatabase database;
    private final Context appContext;

    private BackupRepository(Context context) {
        appContext = context.getApplicationContext();
        database = AppDatabase.getInstance(appContext);
    }

    public static BackupRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (BackupRepository.class) {
                if (instance == null) {
                    instance = new BackupRepository(context);
                }
            }
        }
        return instance;
    }

    public void exportJson(OutputStream output, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                output.write(BackupCodec.toJson(snapshot()).getBytes(StandardCharsets.UTF_8));
                output.flush();
                output.close();
                postSuccess(callback);
            } catch (Exception exception) {
                closeQuietly(output);
                postError(callback, "Could not write the backup: " + exception.getMessage());
            }
        });
    }

    public void exportCsvZip(OutputStream output, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                CsvBackupWriter.write(snapshot(), output);
                output.flush();
                output.close();
                postSuccess(callback);
            } catch (Exception exception) {
                closeQuietly(output);
                postError(callback, "Could not write the CSV backup: " + exception.getMessage());
            }
        });
    }

    public void readJson(InputStream input, Callback<BackupData> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = input.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                input.close();
                BackupData data = BackupCodec.fromJson(
                        new String(buffer.toByteArray(), StandardCharsets.UTF_8));
                AppExecutors.getInstance().mainThread().post(() -> callback.onSuccess(data));
            } catch (BackupException exception) {
                AppExecutors.getInstance().mainThread()
                        .post(() -> callback.onError(exception.getMessage()));
            } catch (Exception exception) {
                AppExecutors.getInstance().mainThread().post(() ->
                        callback.onError("Could not read the file: " + exception.getMessage()));
            }
        });
    }

    public void replaceAll(BackupData data, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                applyToDatabase(database, data);
                AppExecutors.getInstance().mainThread().post(() -> callback.onSuccess(null));
            } catch (Exception exception) {
                AppExecutors.getInstance().mainThread().post(() ->
                        callback.onError("The import failed and your old data was kept. "
                                + exception.getMessage()));
            }
        });
    }

    /** The whole replacement runs in one transaction; any failure rolls it back. */
    public static void applyToDatabase(AppDatabase database, BackupData data) {
        database.runInTransaction(() -> {
            database.completionDao().deleteAll();
            database.subtaskDao().deleteAll();
            database.taskDao().deleteAll();
            database.taskGroupDao().deleteAll();
            database.categoryDao().deleteAll();
            database.noteDao().deleteAll();
            database.readingSessionDao().deleteAll();
            database.readingNoteDao().deleteAll();
            database.readingGoalDao().deleteAll();
            database.readingBookDao().deleteAll();

            for (CategoryEntity category : data.categories) {
                database.categoryDao().insert(category);
            }
            for (TaskGroupEntity group : data.taskGroups) {
                database.taskGroupDao().insert(group);
            }
            for (TaskEntity task : data.tasks) {
                database.taskDao().insert(task);
            }
            for (TaskCompletionEntity completion : data.completions) {
                database.completionDao().upsert(completion);
            }
            for (DailyNoteEntity note : data.notes) {
                database.noteDao().upsert(note);
            }
            for (SubtaskEntity subtask : data.subtasks) {
                subtask.id = 0;
                database.subtaskDao().insert(subtask);
            }
            for (ReadingBookEntity book : data.readingBooks) {
                database.readingBookDao().insert(book);
            }
            for (ReadingSessionEntity session : data.readingSessions) {
                database.readingSessionDao().insert(session);
            }
            for (ReadingNoteEntity note : data.readingNotes) {
                database.readingNoteDao().insert(note);
            }
            for (ReadingGoalEntity goal : data.readingGoals) {
                database.readingGoalDao().upsert(goal);
            }
        });
    }

    public BackupData snapshot() {
        BackupData data = new BackupData();
        data.exportedAt = DateUtils.nowIsoDateTime();
        data.settings.putAll(ThemeManager.exportSettings(appContext));
        data.categories.addAll(database.categoryDao().getAllSync());
        data.taskGroups.addAll(database.taskGroupDao().getAllSync());
        data.tasks.addAll(database.taskDao().getAllSync());
        data.completions.addAll(database.completionDao().getAllSync());
        data.notes.addAll(database.noteDao().getAllSync());
        data.subtasks.addAll(database.subtaskDao().getAllSync());
        data.readingBooks.addAll(database.readingBookDao().getAllSync());
        data.readingSessions.addAll(database.readingSessionDao().getAllSync());
        data.readingNotes.addAll(database.readingNoteDao().getAllSync());
        data.readingGoals.addAll(database.readingGoalDao().getAllSync());
        return data;
    }

    public static void applySettings(Context context, BackupData data) {
        ThemeManager.importSettings(context, data.settings);
    }

    private static void postSuccess(Callback<Void> callback) {
        AppExecutors.getInstance().mainThread().post(() -> callback.onSuccess(null));
    }

    private static void postError(Callback<?> callback, String message) {
        AppExecutors.getInstance().mainThread().post(() -> callback.onError(message));
    }

    private static void closeQuietly(OutputStream output) {
        try {
            output.close();
        } catch (Exception ignored) {
        }
    }
}

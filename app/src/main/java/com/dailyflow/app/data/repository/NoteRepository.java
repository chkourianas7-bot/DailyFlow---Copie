package com.dailyflow.app.data.repository;

import android.content.Context;
import android.os.Handler;

import androidx.lifecycle.LiveData;

import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.dao.DailyNoteDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.utils.DateUtils;

public class NoteRepository {

    private static volatile NoteRepository instance;

    private final DailyNoteDao noteDao;
    private final Handler mainThread;

    private NoteRepository(Context context) {
        AppDatabase database = AppDatabase.getInstance(context.getApplicationContext());
        noteDao = database.noteDao();
        mainThread = AppExecutors.getInstance().mainThread();
    }

    public static NoteRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (NoteRepository.class) {
                if (instance == null) {
                    instance = new NoteRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<DailyNoteEntity> observeNote(String date) {
        return noteDao.observeByDate(date);
    }

    public void save(String date, String content, Callback<DailyNoteEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            String safeContent = content == null ? "" : content;
            if (safeContent.trim().isEmpty()) {
                noteDao.deleteByDate(date);
                mainThread.post(() -> callback.onSuccess(null));
                return;
            }
            DailyNoteEntity note = new DailyNoteEntity(date, safeContent,
                    DateUtils.nowIsoDateTime());
            long id = noteDao.upsert(note);
            note.id = id;
            mainThread.post(() -> callback.onSuccess(note));
        });
    }

    public void delete(String date, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            noteDao.deleteByDate(date);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }
}

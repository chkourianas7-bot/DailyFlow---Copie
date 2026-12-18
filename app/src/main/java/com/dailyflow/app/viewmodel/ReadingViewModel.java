package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.model.ReadingData;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;
import com.dailyflow.app.utils.ReadingStatsEngine;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

public class ReadingViewModel extends AndroidViewModel {

    private final ReadingRepository repository;
    private final MediatorLiveData<ReadingData> readingData = new MediatorLiveData<>();

    private List<ReadingBookEntity> books = Collections.emptyList();
    private List<ReadingSessionEntity> sessions = Collections.emptyList();
    private List<ReadingGoalEntity> goals = Collections.emptyList();

    public ReadingViewModel(@NonNull Application application) {
        super(application);
        repository = ReadingRepository.getInstance(application);

        LiveData<List<ReadingBookEntity>> bookSource = repository.observeBooks();
        LiveData<List<ReadingSessionEntity>> sessionSource = repository.observeSessions();
        LiveData<List<ReadingGoalEntity>> goalSource = repository.observeGoals();
        readingData.addSource(bookSource, list -> {
            books = list == null ? Collections.emptyList() : list;
            rebuild();
        });
        readingData.addSource(sessionSource, list -> {
            sessions = list == null ? Collections.emptyList() : list;
            rebuild();
        });
        readingData.addSource(goalSource, list -> {
            goals = list == null ? Collections.emptyList() : list;
            rebuild();
        });
    }

    public LiveData<ReadingData> getReadingData() {
        return readingData;
    }

    public void refresh() {
        rebuild();
    }

    public void saveGoal(String period, int targetPages, int targetMinutes,
                         Callback<Void> callback) {
        repository.saveGoal(period, targetPages, targetMinutes, callback);
    }

    private void rebuild() {
        readingData.setValue(ReadingStatsEngine.build(
                books, sessions, goals, LocalDate.now()));
    }
}

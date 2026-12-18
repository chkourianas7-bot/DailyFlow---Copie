package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.ReminderScheduler;

import java.time.LocalDate;
import java.util.List;

public class TaskEditorViewModel extends AndroidViewModel {

    private final TaskRepository repository;
    private final TaskLifecycleRepository lifecycleRepository;

    public TaskEditorViewModel(@NonNull Application application) {
        super(application);
        repository = TaskRepository.getInstance(application);
        lifecycleRepository = TaskLifecycleRepository.getInstance(application);
    }

    public LiveData<List<CategoryEntity>> getCategories() {
        return repository.observeCategories();
    }

    public LiveData<TaskEntity> observeTask(long taskId) {
        return repository.observeTask(taskId);
    }

    /** The occurrence row for the editor's displayed date, or null when untouched. */
    public LiveData<TaskCompletionEntity> observeCompletion(long taskId, LocalDate date) {
        String occurrenceDate = date == null ? LocalDate.now().toString() : date.toString();
        return Transformations.map(repository.observeCompletions(), completions -> {
            if (completions == null) {
                return null;
            }
            for (TaskCompletionEntity completion : completions) {
                if (completion.taskId == taskId && occurrenceDate.equals(completion.date)) {
                    return completion;
                }
            }
            return null;
        });
    }

    public LiveData<List<TaskTimeSessionEntity>> observeSessions(long taskId) {
        return lifecycleRepository.observeSessions(taskId);
    }

    public LiveData<List<TaskTimeSessionEntity>> observeSessions(long taskId,
                                                                 LocalDate occurrenceDate) {
        return lifecycleRepository.observeSessions(taskId, occurrenceDate);
    }

    public LiveData<List<TaskActivityEventEntity>> observeEvents(long taskId) {
        return lifecycleRepository.observeEvents(taskId);
    }

    public LiveData<List<TaskNoteEntity>> observeNotes(long taskId) {
        return lifecycleRepository.observeNotes(taskId);
    }

    public void saveTask(TaskEntity task, Callback<Long> callback) {
        repository.saveTask(task, new Callback<TaskEntity>() {
            @Override
            public void onSuccess(TaskEntity saved) {
                ReminderScheduler.schedule(getApplication(), saved);
                callback.onSuccess(saved.id);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    public void setNextAction(long taskId, LocalDate date, String nextAction,
                              Callback<LifecycleResult> callback) {
        lifecycleRepository.setNextAction(taskId, date, nextAction, callback);
    }

    public void startTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        lifecycleRepository.startTask(taskId, date, false, callback);
    }

    public void pauseTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        lifecycleRepository.pauseTask(taskId, date, "", "", callback);
    }

    public void resumeTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        lifecycleRepository.resumeTask(taskId, date, callback);
    }

    public void completeTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        lifecycleRepository.completeTask(taskId, date, "", callback);
    }

    public void reopenTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        lifecycleRepository.reopenTask(taskId, date, callback);
    }

    public void correctSession(long sessionId, long startMillis, long endMillis,
                               String note, Callback<LifecycleResult> callback) {
        lifecycleRepository.correctSession(sessionId, startMillis, endMillis, note, callback);
    }

    public void addNote(long taskId, LocalDate date, String type, String content,
                        Callback<LifecycleResult> callback) {
        lifecycleRepository.addNote(taskId, date, type, content, callback);
    }
}

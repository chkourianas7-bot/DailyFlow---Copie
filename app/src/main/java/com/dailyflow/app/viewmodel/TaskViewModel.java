package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.TaskFilter;
import com.dailyflow.app.data.model.TaskGroup;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.utils.ProgressCalculator;
import com.dailyflow.app.utils.TaskLifecycleRules;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

public class TaskViewModel extends AndroidViewModel {

    private final TaskRepository repository;
    private final TaskLifecycleRepository lifecycleRepository;
    private final MediatorLiveData<List<TaskGroup>> groups = new MediatorLiveData<>();
    private final MutableLiveData<TaskFilter> filter = new MutableLiveData<>(TaskFilter.ALL);
    private final MutableLiveData<String> query = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> favoritesOnly = new MutableLiveData<>(false);
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<LifecycleResult> conflict = new MutableLiveData<>();

    private List<TaskEntity> tasks = Collections.emptyList();
    private List<CategoryEntity> categories = Collections.emptyList();
    private List<TaskCompletionEntity> completions = Collections.emptyList();
    private long pendingStartTaskId;
    private LocalDate pendingStartDate;

    public TaskViewModel(@NonNull Application application) {
        super(application);
        repository = TaskRepository.getInstance(application);
        lifecycleRepository = TaskLifecycleRepository.getInstance(application);

        groups.addSource(repository.observeActiveTasks(), list -> {
            tasks = list == null ? Collections.emptyList() : list;
            recompute();
        });
        groups.addSource(repository.observeCategories(), list -> {
            categories = list == null ? Collections.emptyList() : list;
            recompute();
        });
        groups.addSource(repository.observeCompletions(), list -> {
            completions = list == null ? Collections.emptyList() : list;
            recompute();
        });
        groups.addSource(filter, value -> recompute());
        groups.addSource(query, value -> recompute());
        groups.addSource(favoritesOnly, value -> recompute());
    }

    public LiveData<List<TaskGroup>> getGroups() {
        return groups;
    }

    public LiveData<List<CategoryEntity>> getCategories() {
        return repository.observeCategories();
    }

    public LiveData<TaskFilter> getFilter() {
        return filter;
    }

    public LiveData<Boolean> getFavoritesOnly() {
        return favoritesOnly;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    /** Emits only when starting a task needs permission to pause another timer. */
    public LiveData<LifecycleResult> getConflict() {
        return conflict;
    }

    public void clearMessage() {
        message.setValue(null);
    }

    public void setFilter(TaskFilter value) {
        if (filter.getValue() != value) {
            filter.setValue(value);
        }
    }

    public void setQuery(String value) {
        query.setValue(value == null ? "" : value);
    }

    public void toggleFavoritesOnly() {
        favoritesOnly.setValue(!Boolean.TRUE.equals(favoritesOnly.getValue()));
    }

    public boolean isFavoritesOnly() {
        return Boolean.TRUE.equals(favoritesOnly.getValue());
    }

    public void refresh() {
        recompute();
    }

    private void recompute() {
        groups.setValue(ProgressCalculator.buildTaskGroups(
                tasks,
                categories,
                completions,
                LocalDate.now(),
                filter.getValue() == null ? TaskFilter.ALL : filter.getValue(),
                query.getValue() == null ? "" : query.getValue(),
                Boolean.TRUE.equals(favoritesOnly.getValue())));
    }

    public void toggleDone(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        repository.toggleDone(item.task.id, item.displayDate, new Callback<String>() {
            @Override
            public void onSuccess(String status) {
                message.setValue(getApplication().getString(
                        TaskEntity.STATUS_DONE.equals(status)
                                ? R.string.task_marked_done : R.string.task_marked_todo));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void setStatus(TaskWithCategory item, String status) {
        if (item == null) {
            return;
        }
        repository.setStatus(item.task.id, item.displayDate, status, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(statusMessage(status));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    /** Runs the card's Start/Pause/Resume/Reopen action through the lifecycle repository. */
    public void primaryAction(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        List<String> actions = TaskLifecycleRules.actionsFor(item.status);
        if (actions.isEmpty()) {
            return;
        }
        String action = actions.get(0);
        if (TaskLifecycleRules.ACTION_START.equals(action)) {
            startTask(item.task.id, item.displayDate, false);
        } else if (TaskLifecycleRules.ACTION_PAUSE.equals(action)) {
            lifecycleRepository.pauseTask(item.task.id, item.displayDate,
                    lifecycleCallback(R.string.task_marked_paused));
        } else if (TaskLifecycleRules.ACTION_RESUME.equals(action)) {
            lifecycleRepository.resumeTask(item.task.id, item.displayDate,
                    startConflictCallback(item.task.id, item.displayDate));
        } else if (TaskLifecycleRules.ACTION_COMPLETE.equals(action)) {
            lifecycleRepository.completeTask(item.task.id, item.displayDate,
                    lifecycleCallback(R.string.task_marked_done));
        } else if (TaskLifecycleRules.ACTION_REOPEN.equals(action)) {
            lifecycleRepository.reopenTask(item.task.id, item.displayDate,
                    lifecycleCallback(R.string.task_marked_todo));
        }
    }

    /** Starts the task the user chose after the conflict dialog was shown. */
    public void switchToConflictingTask() {
        if (pendingStartTaskId <= 0 || pendingStartDate == null) {
            clearConflict();
            return;
        }
        long taskId = pendingStartTaskId;
        LocalDate date = pendingStartDate;
        pendingStartTaskId = 0L;
        pendingStartDate = null;
        conflict.setValue(null);
        startTask(taskId, date, true);
    }

    public void clearConflict() {
        pendingStartTaskId = 0L;
        pendingStartDate = null;
        conflict.setValue(null);
    }

    private void startTask(long taskId, LocalDate date, boolean pausePrevious) {
        lifecycleRepository.startTask(taskId, date, pausePrevious,
                startConflictCallback(taskId, date));
    }

    private Callback<LifecycleResult> startConflictCallback(long taskId, LocalDate date) {
        return new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult result) {
                if (result != null
                        && LifecycleResult.OUTCOME_CONFLICT.equals(result.outcome)) {
                    pendingStartTaskId = taskId;
                    pendingStartDate = date;
                    conflict.setValue(result);
                    return;
                }
                reportLifecycleResult(result, R.string.task_marked_progress);
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        };
    }

    private Callback<LifecycleResult> lifecycleCallback(int successMessage) {
        return new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult result) {
                reportLifecycleResult(result, successMessage);
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        };
    }

    private void reportLifecycleResult(LifecycleResult result, int successMessage) {
        if (result != null && result.isSuccess()) {
            message.setValue(getApplication().getString(successMessage));
            return;
        }
        message.setValue(getApplication().getString(R.string.lifecycle_action_failed));
    }

    public void toggleFavorite(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        boolean favorite = !item.task.isFavorite;
        repository.setFavorite(item.task.id, favorite, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(getApplication().getString(
                        favorite ? R.string.favorite_added : R.string.favorite_removed));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void changeCategory(TaskWithCategory item, long categoryId) {
        if (item == null) {
            return;
        }
        repository.changeCategory(item.task.id, categoryId, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(getApplication().getString(R.string.category_changed));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void deleteTask(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        repository.deleteTask(item.task.id, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                ReminderScheduler.cancel(getApplication(), item.task.id);
                message.setValue(getApplication().getString(R.string.task_deleted));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void skipToday(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        repository.skipToday(item.task.id, item.displayDate, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                ReminderScheduler.schedule(getApplication(), item.task);
                message.setValue(getApplication().getString(R.string.task_skipped_today));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void pauseHabit(TaskWithCategory item, java.time.LocalDate resumeDate) {
        if (item == null) {
            return;
        }
        boolean resuming = resumeDate == null;
        repository.pauseTask(item.task.id, resumeDate, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(getApplication().getString(resuming
                        ? R.string.habit_resumed : R.string.habit_paused));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    private String statusMessage(String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return getApplication().getString(R.string.task_marked_done);
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return getApplication().getString(R.string.task_marked_progress);
        }
        if (TaskEntity.STATUS_PAUSED.equals(status)) {
            return getApplication().getString(R.string.task_marked_paused);
        }
        if (TaskEntity.STATUS_CANCELLED.equals(status)) {
            return getApplication().getString(R.string.task_marked_cancelled);
        }
        return getApplication().getString(R.string.task_marked_todo);
    }
}

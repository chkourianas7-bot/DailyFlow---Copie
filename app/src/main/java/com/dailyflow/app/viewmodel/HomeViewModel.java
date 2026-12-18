package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.ActiveTimer;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.OverdueReviewCandidate;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.MonotonicElapsed;
import com.dailyflow.app.utils.ProgressCalculator;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.TaskLifecycleRules;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

public class HomeViewModel extends AndroidViewModel {

    /** Snackbar payload with a reversible action. */
    public static class UndoAction {
        public final String message;
        public final Runnable undo;

        public UndoAction(String message, Runnable undo) {
            this.message = message;
            this.undo = undo;
        }
    }

    private final TaskRepository repository;
    private final TaskLifecycleRepository lifecycleRepository;
    private final MonotonicElapsed elapsedClock = MonotonicElapsed.system();
    private final MediatorLiveData<HomeData> homeData = new MediatorLiveData<>();
    private final MutableLiveData<ActiveTimer> activeTimer = new MutableLiveData<>();
    private final MutableLiveData<LifecycleResult> conflict = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<UndoAction> undoAction = new MutableLiveData<>();
    private final MutableLiveData<OverdueReviewCandidate> overdueCandidate =
            new MutableLiveData<>();

    private List<TaskEntity> tasks = Collections.emptyList();
    private List<CategoryEntity> categories = Collections.emptyList();
    private List<TaskCompletionEntity> completions = Collections.emptyList();
    private List<com.dailyflow.app.data.entity.SubtaskEntity> subtasks = Collections.emptyList();
    private TaskTimeSessionEntity activeSession;
    private long pendingStartTaskId;
    private LocalDate pendingStartDate;

    public HomeViewModel(@NonNull Application application) {
        super(application);
        repository = TaskRepository.getInstance(application);
        lifecycleRepository = TaskLifecycleRepository.getInstance(application);

        homeData.addSource(repository.observeActiveTasks(), list -> {
            tasks = list == null ? Collections.emptyList() : list;
            recompute();
        });
        homeData.addSource(repository.observeCategories(), list -> {
            categories = list == null ? Collections.emptyList() : list;
            recompute();
        });
        homeData.addSource(repository.observeCompletions(), list -> {
            completions = list == null ? Collections.emptyList() : list;
            recompute();
        });
        homeData.addSource(repository.observeSubtasks(), list -> {
            subtasks = list == null ? Collections.emptyList() : list;
            recompute();
        });
        homeData.addSource(lifecycleRepository.observeActiveSession(), session -> {
            activeSession = session;
            recompute();
        });
    }

    public LiveData<HomeData> getHomeData() {
        return homeData;
    }

    /** The single running session, or {@code null} when no timer is active. */
    public LiveData<ActiveTimer> getActiveTimer() {
        return activeTimer;
    }

    /** Emits only when starting a task needs the user's permission to pause another. */
    public LiveData<LifecycleResult> getConflict() {
        return conflict;
    }

    public LiveData<List<CategoryEntity>> getCategories() {
        return repository.observeCategories();
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<UndoAction> getUndoAction() {
        return undoAction;
    }

    /** Oldest past occurrence that still has no overdue decision. */
    public LiveData<OverdueReviewCandidate> getOverdueCandidate() {
        return overdueCandidate;
    }

    public void refreshOverdue() {
        AppExecutors.getInstance().diskIO().execute(() ->
                overdueCandidate.postValue(lifecycleRepository.firstUnreviewedOverdue()));
    }

    public void clearUndoAction() {
        undoAction.setValue(null);
    }

    public void clearMessage() {
        message.setValue(null);
    }

    public void refresh() {
        recompute();
        refreshOverdue();
    }

    private void recompute() {
        LocalDate today = LocalDate.now();
        homeData.setValue(ProgressCalculator.buildHomeData(
                tasks, categories, completions, subtasks, today));
        activeTimer.setValue(buildActiveTimer());
    }

    private ActiveTimer buildActiveTimer() {
        TaskTimeSessionEntity session = activeSession;
        if (session == null) {
            return null;
        }
        TaskEntity task = null;
        for (TaskEntity candidate : tasks) {
            if (candidate.id == session.taskId) {
                task = candidate;
                break;
            }
        }
        if (task == null) {
            return null;
        }
        String nextAction = "";
        for (TaskCompletionEntity completion : completions) {
            if (completion.taskId == session.taskId
                    && session.occurrenceDate.equals(completion.date)) {
                nextAction = completion.nextAction == null ? "" : completion.nextAction;
                break;
            }
        }
        return ActiveTimer.from(session, task, nextAction,
                elapsedClock.elapsedMillis(session.id, session.startedAtEpochMillis));
    }

    /** Creates a minimal one-time task for today without opening the full editor. */
    public void saveQuickTask(String title, long categoryId) {
        saveQuickTask(title, categoryId, null, TaskEntity.PRIORITY_NORMAL);
    }

    public void saveQuickTask(String title, long categoryId, String time, String priority) {
        if (title == null || title.trim().isEmpty() || categoryId <= 0) {
            return;
        }
        TaskEntity task = new TaskEntity();
        task.title = title.trim();
        task.categoryId = categoryId;
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = ScheduleEngine.RULE_NONE;
        task.startDate = DateUtils.todayIso();
        task.status = TaskEntity.STATUS_TODO;
        task.createdAt = DateUtils.nowIsoDateTime();
        task.priority = priority == null ? TaskEntity.PRIORITY_NORMAL : priority;
        if (time != null && !time.isEmpty()) {
            task.reminderEnabled = true;
            task.reminderTime = time;
            task.reminderType = TaskEntity.REMINDER_NOTIFICATION;
        }
        repository.saveTask(task, new Callback<TaskEntity>() {
            @Override
            public void onSuccess(TaskEntity saved) {
                ReminderScheduler.schedule(getApplication(), saved);
                message.setValue(getApplication().getString(R.string.task_saved));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void toggleDone(TaskWithCategory item) {        if (item == null) {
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

    /** Swipe-right action. Always ends in Done and offers Undo. */
    public void completeWithUndo(TaskWithCategory item) {
        if (item == null || item.isDone()) {
            return;
        }
        String previous = item.status;
        repository.setStatus(item.task.id, item.displayDate, TaskEntity.STATUS_DONE,
                new Callback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        undoAction.setValue(new UndoAction(
                                getApplication().getString(R.string.task_marked_done),
                                () -> repository.setStatus(item.task.id, item.displayDate,
                                        previous, new Callback<Void>() {
                                            @Override
                                            public void onSuccess(Void ignored) {
                                            }

                                            @Override
                                            public void onError(String error) {
                                            }
                                        })));
                    }

                    @Override
                    public void onError(String error) {
                        message.setValue(error);
                    }
                });
    }

    /** Swipe-left action: tomorrow for one-time tasks, skip one occurrence for habits. */
    public void moveToTomorrowWithUndo(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        String previousStatus = item.status;
        String previousStart = item.task.startDate;
        String previousPaused = item.task.pausedUntil;
        repository.moveToTomorrow(item.task.id, item.displayDate, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                ReminderScheduler.schedule(getApplication(), item.task);
                String label = getApplication().getString(R.string.task_moved_tomorrow);
                undoAction.setValue(new UndoAction(label, () -> {
                    if (com.dailyflow.app.utils.ScheduleEngine.isRecurring(item.task)) {
                        repository.setStatus(item.task.id, item.displayDate, previousStatus,
                                noop());
                    } else {
                        LocalDate original = DateUtils.parseDate(previousStart);
                        if (original != null) {
                            repository.setStartDate(item.task.id, original, noop());
                        }
                    }
                }));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void skipTodayWithUndo(TaskWithCategory item) {
        if (item == null) {
            return;
        }
        String previous = item.status;
        repository.skipToday(item.task.id, item.displayDate, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                ReminderScheduler.cancel(getApplication(), item.task.id);
                ReminderScheduler.schedule(getApplication(), item.task);
                undoAction.setValue(new UndoAction(
                        getApplication().getString(R.string.task_skipped_today),
                        () -> repository.setStatus(item.task.id, item.displayDate, previous,
                                noop())));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    public void pauseHabit(TaskWithCategory item, LocalDate resumeDate) {
        if (item == null) {
            return;
        }
        String previousPaused = item.task.pausedUntil;
        boolean resuming = resumeDate == null;
        repository.pauseTask(item.task.id, resumeDate, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                ReminderScheduler.schedule(getApplication(), item.task);
                String label = resuming
                        ? getApplication().getString(R.string.habit_resumed)
                        : resumeDate.getYear() >= 9999
                        ? getApplication().getString(R.string.habit_paused)
                        : getApplication().getString(R.string.habit_paused_until,
                        DateUtils.formatMediumDate(resumeDate));
                undoAction.setValue(new UndoAction(label,
                        () -> repository.pauseTask(item.task.id,
                                DateUtils.parseDate(previousPaused), noop())));
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        });
    }

    private Callback<Void> noop() {
        return new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
            }

            @Override
            public void onError(String error) {
                message.setValue(error);
            }
        };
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

    /** Pauses the timer currently shown on the Home card. */
    public void pauseActiveTask() {
        ActiveTimer timer = activeTimer.getValue();
        if (timer == null) {
            return;
        }
        lifecycleRepository.pauseTask(timer.taskId, dateOf(timer),
                lifecycleCallback(R.string.task_marked_paused));
    }

    /** Completes the task whose timer is currently running. */
    public void completeActiveTask() {
        ActiveTimer timer = activeTimer.getValue();
        if (timer == null) {
            return;
        }
        lifecycleRepository.completeTask(timer.taskId, dateOf(timer),
                lifecycleCallback(R.string.task_marked_done));
    }

    /** Records the overdue decision and refreshes the Home candidate afterwards. */
    public void reviewOverdue(long taskId, LocalDate date, String reasonCode,
                              String explanation, String action) {
        reviewOverdue(taskId, date, reasonCode, explanation, action, null, null);
    }

    public void reviewOverdue(long taskId, LocalDate date, String reasonCode,
                              String explanation, String action, LocalDate rescheduleTo,
                              String priority) {
        lifecycleRepository.reviewOverdue(taskId, date, reasonCode, explanation,
                action, rescheduleTo, priority, new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        message.setValue(getApplication().getString(
                                result != null && result.isSuccess()
                                        ? R.string.overdue_reviewed
                                        : R.string.overdue_review_failed));
                        refreshOverdue();
                    }

                    @Override
                    public void onError(String error) {
                        message.setValue(error == null || error.isEmpty()
                                ? getApplication().getString(R.string.overdue_review_failed)
                                : error);
                        refreshOverdue();
                    }
                });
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

    /**
     * Start and Resume can fail with CONFLICT when another timer owns the slot. The
     * dialog is only shown for that outcome; every other result is a message.
     */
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

    private LocalDate dateOf(ActiveTimer timer) {
        return DateUtils.parseDateOr(timer.occurrenceDate, LocalDate.now());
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

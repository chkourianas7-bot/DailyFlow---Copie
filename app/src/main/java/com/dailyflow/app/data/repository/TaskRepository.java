package com.dailyflow.app.data.repository;

import android.content.Context;
import android.os.Handler;

import androidx.lifecycle.LiveData;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.dao.CategoryDao;
import com.dailyflow.app.data.dao.DailyNoteDao;
import com.dailyflow.app.data.dao.TaskActivityEventDao;
import com.dailyflow.app.data.dao.TaskCompletionDao;
import com.dailyflow.app.data.dao.TaskDao;
import com.dailyflow.app.data.dao.TaskGroupDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.data.model.DataOverview;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.widget.TodayWidgetProvider;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class TaskRepository {

    private static volatile TaskRepository instance;

    private static final DateTimeFormatter STORAGE_TIME =
            DateTimeFormatter.ofPattern("HH:mm", Locale.US);

    private final Context appContext;
    private final AppDatabase database;
    private final TaskDao taskDao;
    private final TaskGroupDao taskGroupDao;
    private final TaskCompletionDao completionDao;
    private final TaskActivityEventDao eventDao;
    private final CategoryDao categoryDao;
    private final DailyNoteDao noteDao;
    private final TaskLifecycleRepository lifecycleRepository;
    private final Handler mainThread;

    private TaskRepository(Context context) {
        appContext = context.getApplicationContext();
        database = AppDatabase.getInstance(appContext);
        taskDao = database.taskDao();
        taskGroupDao = database.taskGroupDao();
        completionDao = database.completionDao();
        eventDao = database.taskActivityEventDao();
        categoryDao = database.categoryDao();
        noteDao = database.noteDao();
        lifecycleRepository = TaskLifecycleRepository.getInstance(appContext);
        mainThread = AppExecutors.getInstance().mainThread();
    }

    public static TaskRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (TaskRepository.class) {
                if (instance == null) {
                    instance = new TaskRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<List<TaskEntity>> observeActiveTasks() {
        return taskDao.observeActive();
    }

    public LiveData<List<CategoryEntity>> observeCategories() {
        return categoryDao.observeAll();
    }

    public LiveData<List<TaskCompletionEntity>> observeCompletions() {
        return completionDao.observeAll();
    }

    public LiveData<List<com.dailyflow.app.data.entity.SubtaskEntity>> observeSubtasks() {
        return database.subtaskDao().observeAll();
    }

    public LiveData<List<com.dailyflow.app.data.entity.SubtaskEntity>> observeSubtasks(long taskId) {
        return database.subtaskDao().observeForTask(taskId);
    }

    public LiveData<TaskEntity> observeTask(long taskId) {
        return taskDao.observeById(taskId);
    }

    public void saveTask(TaskEntity task, Callback<TaskEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            String title = task.title == null ? "" : task.title.trim();
            if (title.isEmpty()) {
                postError(callback, appContext.getString(R.string.title_required));
                return;
            }
            LocalDate start = DateUtils.parseDate(task.startDate);
            if (start == null) {
                postError(callback, appContext.getString(R.string.invalid_date));
                return;
            }
            LocalDate due = null;
            if (task.dueDate != null && !task.dueDate.trim().isEmpty()) {
                due = DateUtils.parseDate(task.dueDate);
                if (due == null) {
                    postError(callback, appContext.getString(R.string.invalid_date));
                    return;
                }
                if (due.isBefore(start)) {
                    postError(callback, appContext.getString(R.string.due_before_start));
                    return;
                }
            }
            if (categoryDao.getByIdSync(task.categoryId) == null) {
                postError(callback, appContext.getString(R.string.error_category_not_found));
                return;
            }

            String type = TaskEntity.TYPE_RECURRING.equals(task.taskType)
                    ? TaskEntity.TYPE_RECURRING : TaskEntity.TYPE_ONE_TIME;
            String rule = ScheduleEngine.normalizeRule(task.repeatRule);
            if (TaskEntity.TYPE_RECURRING.equals(type)) {
                if (ScheduleEngine.RULE_NONE.equals(rule)) {
                    postError(callback, appContext.getString(R.string.select_repeat));
                    return;
                }
                if (rule.startsWith(ScheduleEngine.RULE_DAYS_PREFIX)
                        && ScheduleEngine.parseSpecificDays(rule).isEmpty()) {
                    postError(callback, appContext.getString(R.string.select_days));
                    return;
                }
            } else {
                rule = ScheduleEngine.RULE_NONE;
            }

            if (task.reminderEnabled) {
                LocalTime time = DateUtils.parseTime(task.reminderTime);
                if (time == null) {
                    postError(callback, appContext.getString(R.string.reminder_time_required));
                    return;
                }
                task.reminderTime = time.format(STORAGE_TIME);
                if (!TaskEntity.REMINDER_ALARM.equals(task.reminderType)) {
                    task.reminderType = TaskEntity.REMINDER_NOTIFICATION;
                }
            } else {
                task.reminderType = TaskEntity.REMINDER_NONE;
                task.reminderTime = null;
            }
            if (task.alarmSound == null) {
                task.alarmSound = "";
            }
            if (task.notificationSound == null) {
                task.notificationSound = "";
            }

            TaskEntity existing = task.id == 0 ? null : taskDao.getByIdSync(task.id);
            if (task.id != 0 && existing == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            String previousDueDate = existing == null ? null : existing.dueDate;

            task.title = title;
            task.taskType = type;
            task.repeatRule = rule;
            task.startDate = DateUtils.toIso(start);
            task.dueDate = due == null ? null : DateUtils.toIso(due);
            if (!TaskEntity.STATUS_TODO.equals(task.status)
                    && !TaskEntity.STATUS_IN_PROGRESS.equals(task.status)
                    && !TaskEntity.STATUS_PAUSED.equals(task.status)
                    && !TaskEntity.STATUS_CANCELLED.equals(task.status)
                    && !TaskEntity.STATUS_DONE.equals(task.status)) {
                task.status = TaskEntity.STATUS_TODO;
            }
            if (task.originalDueDate == null || task.originalDueDate.trim().isEmpty()) {
                if (existing != null && existing.originalDueDate != null
                        && !existing.originalDueDate.trim().isEmpty()) {
                    task.originalDueDate = existing.originalDueDate;
                } else {
                    // The first deadline ever set becomes the permanent original.
                    task.originalDueDate = task.dueDate;
                }
            }
            if (task.createdAt == null || task.createdAt.isEmpty()) {
                task.createdAt = DateUtils.nowIsoDateTime();
            }

            if (task.priority == null || (!TaskEntity.PRIORITY_LOW.equals(task.priority)
                    && !TaskEntity.PRIORITY_HIGH.equals(task.priority))) {
                task.priority = TaskEntity.PRIORITY_NORMAL;
            }

            database.runInTransaction(() -> {
                boolean created = task.id == 0;
                if (created) {
                    task.id = taskDao.insert(task);
                } else {
                    taskDao.update(task);
                }
                String nowIso = DateUtils.nowIsoDateTime();
                if (created) {
                    insertActivityEvent(task.id, "", TaskActivityEventEntity.TYPE_CREATED,
                            "", task.status, nowIso);
                } else if (!sameText(previousDueDate, task.dueDate)) {
                    insertActivityEvent(task.id, "",
                            TaskActivityEventEntity.TYPE_DEADLINE_CHANGED,
                            previousDueDate == null ? "" : previousDueDate,
                            task.dueDate == null ? "" : task.dueDate, nowIso);
                }
                if (task.subtasks != null) {
                    database.subtaskDao().deleteForTask(task.id);
                    int order = 0;
                    for (SubtaskEntity subtask : task.subtasks) {
                        String subtaskTitle = subtask.title == null ? "" : subtask.title.trim();
                        if (subtaskTitle.isEmpty()) {
                            continue;
                        }
                        subtask.id = 0;
                        subtask.taskId = task.id;
                        subtask.title = subtaskTitle;
                        subtask.sortOrder = order++;
                        database.subtaskDao().insert(subtask);
                    }
                }
            });
            syncAfterChange(task);
            mainThread.post(() -> callback.onSuccess(task));
        });
    }

    /**
     * Ordinary delete now archives. Archived tasks disappear from lists and reminders
     * but keep completions, sessions and activity history for reports.
     */
    public void deleteTask(long taskId, Callback<Void> callback) {
        archiveTask(taskId, callback);
    }

    /**
     * Intentional permanent delete. Only an explicit destructive confirmation should
     * call this; it cascades every lifecycle row for the task and cannot be undone
     * without a backup.
     */
    public void deleteTaskPermanently(long taskId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            taskDao.deleteById(taskId);
            ReminderScheduler.cancel(appContext, taskId);
            TodayWidgetProvider.refresh(appContext);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void archiveTask(long taskId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            taskDao.setArchived(taskId, true);
            ReminderScheduler.cancel(appContext, taskId);
            TodayWidgetProvider.refresh(appContext);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void setStatus(long taskId, LocalDate date, String status, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = applyStatusSync(
                    taskId, date == null ? LocalDate.now() : date, normalizeStatus(status));
            if (!result.isSuccess()) {
                postLifecycleError(callback, result);
                return;
            }
            syncAfterChange(taskDao.getByIdSync(taskId));
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void toggleDone(long taskId, LocalDate date, Callback<String> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LocalDate targetDate = date == null ? LocalDate.now() : date;
            TaskCompletionEntity existing = completionDao.getForDateSync(
                    taskId, targetDate.toString());
            String current = existing == null
                    ? TaskEntity.STATUS_TODO : normalizeStatus(existing.status);
            String next = TaskEntity.STATUS_DONE.equals(current)
                    ? TaskEntity.STATUS_TODO : TaskEntity.STATUS_DONE;
            LifecycleResult result = TaskEntity.STATUS_DONE.equals(next)
                    ? lifecycleRepository.completeTaskSync(taskId, targetDate, "")
                    : lifecycleRepository.reopenTaskSync(taskId, targetDate);
            if (!result.isSuccess()) {
                postLifecycleError(callback, result);
                return;
            }
            syncAfterChange(taskDao.getByIdSync(taskId));
            mainThread.post(() -> callback.onSuccess(next));
        });
    }

    private boolean writeStatus(long taskId, LocalDate date, String status) {
        if (taskDao.getByIdSync(taskId) == null) {
            return false;
        }
        LifecycleResult result = applyStatusSync(
                taskId, date == null ? LocalDate.now() : date, normalizeStatus(status));
        if (!result.isSuccess()) {
            return false;
        }
        syncAfterChange(taskDao.getByIdSync(taskId));
        return true;
    }

    private LifecycleResult applyStatusSync(long taskId, LocalDate date, String status) {
        switch (status) {
            case TaskEntity.STATUS_TODO:
                return lifecycleRepository.reopenTaskSync(taskId, date);
            case TaskEntity.STATUS_IN_PROGRESS:
                return lifecycleRepository.startTaskSync(taskId, date, false);
            case TaskEntity.STATUS_PAUSED:
                return lifecycleRepository.pauseTaskSync(taskId, date, "", "");
            case TaskEntity.STATUS_DONE:
                return lifecycleRepository.completeTaskSync(taskId, date, "");
            case TaskEntity.STATUS_CANCELLED:
                return lifecycleRepository.cancelTaskSync(taskId, date, "", "");
            case TaskEntity.STATUS_SKIPPED:
                return lifecycleRepository.skipTaskSync(taskId, date);
            default:
                return LifecycleResult.invalid(taskId, "unknown-status");
        }
    }

    /** Excludes one occurrence from today's list and from statistics. */
    public void skipToday(long taskId, LocalDate date, Callback<Void> callback) {
        setStatus(taskId, date, TaskEntity.STATUS_SKIPPED, callback);
    }

    /**
     * Moves a one-time task to tomorrow. A recurring occurrence is skipped instead,
     * because its next occurrence already lands on the following scheduled day.
     */
    public void moveToTomorrow(long taskId, LocalDate date, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            if (ScheduleEngine.isRecurring(task)) {
                writeStatus(taskId, date == null ? LocalDate.now() : date,
                        TaskEntity.STATUS_SKIPPED);
            } else {
                LocalDate tomorrow = (date == null ? LocalDate.now() : date).plusDays(1);
                task.startDate = DateUtils.toIso(tomorrow);
                LocalDate due = DateUtils.parseDate(task.dueDate);
                if (due != null && due.isBefore(tomorrow)) {
                    task.dueDate = DateUtils.toIso(tomorrow);
                }
                taskDao.update(task);
            }
            syncAfterChange(task);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void setStartDate(long taskId, LocalDate startDate, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            task.startDate = DateUtils.toIso(startDate);
            LocalDate due = DateUtils.parseDate(task.dueDate);
            if (due != null && due.isBefore(startDate)) {
                task.dueDate = DateUtils.toIso(startDate);
            }
            taskDao.update(task);
            syncAfterChange(task);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /** pauseResumeDate null resumes the task immediately. */
    public void pauseTask(long taskId, LocalDate pauseResumeDate, Callback<Void> callback) {        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            task.pausedUntil = pauseResumeDate == null ? null : DateUtils.toIso(pauseResumeDate);
            taskDao.update(task);
            syncAfterChange(task);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /**
     * Marks every linked reading task that is scheduled on the session date as done.
     * Called by the reading tracker after a session is stored, so habit progress and
     * the home widget stay in sync without duplicating task write logic.
     */
    public void completeLinkedReadingTasks(long bookId, LocalDate date) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (bookId <= 0) {
                return;
            }
            LocalDate target = date == null ? LocalDate.now() : date;
            List<TaskEntity> linked = taskDao.getByReadingBookSync(bookId);
            for (TaskEntity task : linked) {
                if (!ScheduleEngine.isScheduledOn(task, target)) {
                    continue;
                }
                TaskCompletionEntity existing = completionDao.getForDateSync(
                        task.id, target.toString());
                String status = existing == null
                        ? task.status : normalizeStatus(existing.status);
                if (TaskEntity.STATUS_DONE.equals(status)) {
                    continue;
                }
                writeStatus(task.id, target, TaskEntity.STATUS_DONE);
            }
            TodayWidgetProvider.refresh(appContext);
        });
    }

    public void setSubtaskDone(long subtaskId, boolean done, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            database.subtaskDao().setDone(subtaskId, done);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void setFavorite(long taskId, boolean favorite, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            taskDao.setFavorite(taskId, favorite);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    public void changeCategory(long taskId, long categoryId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (categoryDao.getByIdSync(categoryId) == null) {
                postError(callback, appContext.getString(R.string.error_category_not_found));
                return;
            }
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            task.categoryId = categoryId;
            taskDao.update(task);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /* ---------------------------------------------------------------- Task groups */

    public LiveData<List<TaskGroupEntity>> observeTaskGroups() {
        return taskGroupDao.observeAll();
    }

    public List<TaskGroupEntity> getTaskGroupsSync() {
        return taskGroupDao.getAllSync();
    }

    public TaskGroupEntity getTaskGroupSync(long groupId) {
        return taskGroupDao.getByIdSync(groupId);
    }

    public List<TaskEntity> getTasksForGroupSync(long groupId) {
        return taskDao.getRoutedTasksForGroupSync(groupId);
    }

    public LiveData<List<TaskEntity>> observeTasksForGroup(long groupId) {
        return taskDao.observeRoutedTasksForGroup(groupId);
    }

    public int countTasksInGroup(long groupId) {
        return taskGroupDao.countTasksInGroup(groupId);
    }

    public void saveTaskGroup(TaskGroupEntity group, Callback<TaskGroupEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            String name = group.name == null ? "" : group.name.trim();
            if (name.isEmpty()) {
                postError(callback, appContext.getString(R.string.group_name_required));
                return;
            }
            if (group.createdAt == null || group.createdAt.isEmpty()) {
                group.createdAt = DateUtils.nowIsoDateTime();
            }
            long id;
            if (group.id == 0) {
                id = taskGroupDao.insert(group);
                group.id = id;
            } else {
                taskGroupDao.update(group);
                id = group.id;
            }
            mainThread.post(() -> callback.onSuccess(group));
        });
    }

    public void deleteTaskGroup(long groupId, boolean deleteTasks, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskGroupEntity group = taskGroupDao.getByIdSync(groupId);
            if (group == null) {
                postError(callback, appContext.getString(R.string.error_group_not_found));
                return;
            }
            database.runInTransaction(() -> {
                if (deleteTasks) {
                    List<TaskEntity> routed = taskDao.getRoutedTasksForGroupSync(groupId);
                    for (TaskEntity task : routed) {
                        taskDao.deleteById(task.id);
                        ReminderScheduler.cancel(appContext, task.id);
                    }
                } else {
                    taskDao.setGroupForGroup(groupId);
                }
                taskGroupDao.delete(group);
            });
            TodayWidgetProvider.refresh(appContext);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /** Routes a task into a group. Passing {@code groupId = null} unroutes the task. */
    public void routeTask(long taskId, Long groupId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                postError(callback, appContext.getString(R.string.error_task_not_found));
                return;
            }
            if (groupId != null && taskGroupDao.getByIdSync(groupId) == null) {
                postError(callback, appContext.getString(R.string.error_group_not_found));
                return;
            }
            taskDao.setGroup(taskId, groupId);
            syncAfterChange(task);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /* ---------------------------------------------------------------- */

    public void getDataOverview(Callback<DataOverview> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            DataOverview overview = new DataOverview(
                    taskDao.countActiveSync(),
                    categoryDao.countSync(),
                    completionDao.countSync(),
                    noteDao.countSync()
            );
            mainThread.post(() -> callback.onSuccess(overview));
        });
    }

    public void getActiveTasksForReschedule(Callback<List<TaskEntity>> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<TaskEntity> tasks = taskDao.getActiveSync();
            mainThread.post(() -> callback.onSuccess(tasks));
        });
    }

    public void clearAllData(Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            database.runInTransaction(() -> {
                database.dailyReviewDao().deleteAll();
                database.taskOverdueReviewDao().deleteAll();
                database.taskReminderDao().deleteAll();
                database.taskPostponementDao().deleteAll();
                database.taskNoteDao().deleteAll();
                database.taskActivityEventDao().deleteAll();
                database.taskTimeSessionDao().deleteAll();
                completionDao.deleteAll();
                database.subtaskDao().deleteAll();
                taskDao.deleteAll();
                taskGroupDao.deleteAll();
                categoryDao.deleteAll();
                noteDao.deleteAll();
                database.readingSessionDao().deleteAll();
                database.readingNoteDao().deleteAll();
                database.readingGoalDao().deleteAll();
                database.readingBookDao().deleteAll();
                for (CategoryEntity category : CategoryRepository.buildDefaults(appContext)) {
                    categoryDao.insert(category);
                }
            });
            TodayWidgetProvider.refresh(appContext);
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    /** Keeps alarms/work and the home-screen widget in sync after a data change. */
    private void syncAfterChange(TaskEntity task) {
        if (task != null) {
            ReminderScheduler.schedule(appContext, task);
        }
        TodayWidgetProvider.refresh(appContext);
    }

    private static String normalizeStatus(String status) {
        if (TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_IN_PROGRESS.equals(status)
                || TaskEntity.STATUS_PAUSED.equals(status)
                || TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)) {
            return status;
        }
        return TaskEntity.STATUS_TODO;
    }

    private void insertActivityEvent(long taskId, String dateIso, String type,
                                     String from, String to, String nowIso) {
        TaskActivityEventEntity event = new TaskActivityEventEntity();
        event.taskId = taskId;
        event.occurrenceDate = dateIso == null ? "" : dateIso;
        event.type = type;
        event.fromStatus = from == null ? "" : from;
        event.toStatus = to == null ? "" : to;
        event.createdAt = nowIso;
        eventDao.insert(event);
    }

    private static boolean sameText(String first, String second) {
        String a = first == null ? "" : first;
        String b = second == null ? "" : second;
        return a.equals(b);
    }

    private void postLifecycleError(Callback<?> callback, LifecycleResult result) {
        String message = LifecycleResult.OUTCOME_NOT_FOUND.equals(result.outcome)
                ? appContext.getString(R.string.error_task_not_found)
                : appContext.getString(R.string.error_generic);
        mainThread.post(() -> callback.onError(message));
    }

    private void postError(Callback<?> callback, String message) {
        mainThread.post(() -> callback.onError(message));
    }
}

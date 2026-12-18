package com.dailyflow.app.data.repository;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import android.os.Handler;

import androidx.lifecycle.LiveData;

import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.dao.DailyReviewDao;
import com.dailyflow.app.data.dao.TaskActivityEventDao;
import com.dailyflow.app.data.dao.TaskCompletionDao;
import com.dailyflow.app.data.dao.TaskDao;
import com.dailyflow.app.data.dao.TaskNoteDao;
import com.dailyflow.app.data.dao.TaskOverdueReviewDao;
import com.dailyflow.app.data.dao.TaskPostponementDao;
import com.dailyflow.app.data.dao.TaskReminderDao;
import com.dailyflow.app.data.dao.TaskTimeSessionDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskReminderEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.ActiveTimer;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.OverdueReviewCandidate;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ProgressCalculator;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.TaskLifecycleRules;
import com.dailyflow.app.utils.TimeTrackingEngine;
import com.dailyflow.app.widget.TodayWidgetProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Single write path for task lifecycle state, time sessions and activity history.
 *
 * <p>Every mutation runs inside a Room transaction. Validation happens before any
 * write, so an invalid transition commits nothing. A unique-index failure (only one
 * running session is allowed) rolls the whole transaction back and is reported as a
 * conflict instead of leaving a half-started timer. Closed sessions are never deleted
 * or rewritten; corrections are append-only.</p>
 */
public final class TaskLifecycleRepository {

    private static volatile TaskLifecycleRepository instance;

    private final Context appContext;
    private final AppDatabase database;
    private final TaskDao taskDao;
    private final TaskCompletionDao completionDao;
    private final TaskTimeSessionDao sessionDao;
    private final TaskActivityEventDao eventDao;
    private final TaskNoteDao taskNoteDao;
    private final TaskPostponementDao postponementDao;
    private final TaskReminderDao reminderDao;
    private final TaskOverdueReviewDao overdueReviewDao;
    private final DailyReviewDao dailyReviewDao;
    private final BootCountProvider bootCountProvider;
    private final Handler mainThread;

    TaskLifecycleRepository(Context context, AppDatabase database,
                            BootCountProvider bootCountProvider) {
        this.appContext = context.getApplicationContext();
        this.database = database;
        this.taskDao = database.taskDao();
        this.completionDao = database.completionDao();
        this.sessionDao = database.taskTimeSessionDao();
        this.eventDao = database.taskActivityEventDao();
        this.taskNoteDao = database.taskNoteDao();
        this.postponementDao = database.taskPostponementDao();
        this.reminderDao = database.taskReminderDao();
        this.overdueReviewDao = database.taskOverdueReviewDao();
        this.dailyReviewDao = database.dailyReviewDao();
        this.bootCountProvider = bootCountProvider;
        this.mainThread = AppExecutors.getInstance().mainThread();
    }

    public static TaskLifecycleRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (TaskLifecycleRepository.class) {
                if (instance == null) {
                    Context appContext = context.getApplicationContext();
                    instance = new TaskLifecycleRepository(
                            appContext,
                            AppDatabase.getInstance(appContext),
                            new SystemBootCountProvider(appContext));
                }
            }
        }
        return instance;
    }

    public LiveData<TaskTimeSessionEntity> observeActiveSession() {
        return sessionDao.observeActive();
    }

    public LiveData<List<TaskTimeSessionEntity>> observeSessions(long taskId) {
        return sessionDao.observeForTask(taskId);
    }

    /**
     * Session history for a single occurrence so a historical or non-today editor
     * never mixes in sessions from other days.
     */
    public LiveData<List<TaskTimeSessionEntity>> observeSessions(long taskId,
                                                                 LocalDate occurrenceDate) {
        String dateIso = occurrenceDate == null
                ? LocalDate.now().toString() : occurrenceDate.toString();
        return sessionDao.observeForOccurrence(taskId, dateIso);
    }

    /** Full activity timeline, newest first. */
    public LiveData<List<TaskActivityEventEntity>> observeEvents(long taskId) {
        return eventDao.observeForTask(taskId);
    }

    /** Typed notes for a task, newest first. */
    public LiveData<List<TaskNoteEntity>> observeNotes(long taskId) {
        return taskNoteDao.observeForTask(taskId);
    }

    // ---------------------------------------------------------------- commands

    public void startTask(long taskId, LocalDate date, boolean pausePrevious,
                          Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = startTaskSync(taskId, date, pausePrevious);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void pauseTask(long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        pauseTask(taskId, date, "", "", callback);
    }

    public void pauseTask(long taskId, LocalDate date, String reasonCode, String reasonText,
                          Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = pauseTaskSync(taskId, date, reasonCode, reasonText);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void resumeTask(long taskId, LocalDate date,
                           Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = resumeTaskSync(taskId, date);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void completeTask(long taskId, LocalDate date,
                             Callback<LifecycleResult> callback) {
        completeTask(taskId, date, "", callback);
    }

    public void completeTask(long taskId, LocalDate date, String note,
                             Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = completeTaskSync(taskId, date, note);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void cancelTask(long taskId, LocalDate date,
                           Callback<LifecycleResult> callback) {
        cancelTask(taskId, date, "", "", callback);
    }

    public void cancelTask(long taskId, LocalDate date, String reasonCode,
                           String reasonText, Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = cancelTaskSync(taskId, date, reasonCode, reasonText);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void reopenTask(long taskId, LocalDate date,
                           Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = reopenTaskSync(taskId, date);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void skipTask(long taskId, LocalDate date,
                         Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = skipTaskSync(taskId, date);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void setNextAction(long taskId, LocalDate date, String nextAction,
                              Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = setNextActionSync(taskId, date, nextAction);
            postResult(callback, result);
        });
    }

    public void addNote(long taskId, LocalDate date, String type, String content,
                        Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = addNoteSync(taskId, date, type, content);
            postResult(callback, result);
        });
    }

    public void doLater(long taskId, LocalDate date, LocalDateTime triggerAt,
                        String reasonCode, String reasonText,
                        Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = doLaterSync(
                    taskId, date, triggerAt, reasonCode, reasonText);
            postResult(callback, result);
        });
    }

    public void dismissReminder(long taskId, LocalDate date,
                                Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = dismissReminderSync(taskId, date);
            postResult(callback, result);
        });
    }

    public void correctSession(long sessionId, long startMillis, long endMillis,
                               String note, Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = correctSessionSync(
                    sessionId, startMillis, endMillis, note);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void addManualSession(long taskId, LocalDate date, long startMillis,
                                 long endMillis, String note,
                                 Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = addManualSessionSync(
                    taskId, date, startMillis, endMillis, note);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void reviewOverdue(long taskId, LocalDate date, String reasonCode,
                              String explanation, String action,
                              Callback<LifecycleResult> callback) {
        reviewOverdue(taskId, date, reasonCode, explanation, action, null, null,
                callback);
    }

    /**
     * Records the overdue decision and applies its side effect in the same transaction.
     * Reschedule requires a target date; Change priority requires LOW, NORMAL or HIGH.
     */
    public void reviewOverdue(long taskId, LocalDate date, String reasonCode,
                              String explanation, String action, LocalDate rescheduleTo,
                              String priority, Callback<LifecycleResult> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            LifecycleResult result = reviewOverdueSync(
                    taskId, date, reasonCode, explanation, action, rescheduleTo,
                    priority);
            refreshAfter(result);
            postResult(callback, result);
        });
    }

    public void recoverInterruptedSessions(Callback<Integer> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            int changed = 0;
            try {
                changed = new TimeTrackingRecovery(database, bootCountProvider).recover();
            } catch (Exception ignored) {
                // Recovery must never block app start or a boot broadcast.
            }
            if (changed > 0) {
                TodayWidgetProvider.refresh(appContext);
            }
            if (callback != null) {
                final int count = changed;
                mainThread.post(() -> callback.onSuccess(count));
            }
        });
    }

    // ------------------------------------------------------------ sync cores

    LifecycleResult startTaskSync(long taskId, LocalDate date, boolean pausePrevious) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }

            TaskTimeSessionEntity active = sessionDao.getActiveSync();
            if (active != null && active.taskId == taskId
                    && dateIso.equals(active.occurrenceDate)) {
                // Duplicate Start from a second notification or a double tap.
                return LifecycleResult.success(taskId);
            }
            if (active != null && !pausePrevious) {
                TaskEntity activeTask = taskDao.getByIdSync(active.taskId);
                return LifecycleResult.conflict(taskId, active.taskId,
                        activeTask == null ? "" : activeTask.title);
            }
            if (active != null) {
                pauseForSwitch(active, now, nowIso);
            }

            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            boolean alreadyActive = sessionDao.getActiveForTaskSync(taskId, dateIso) != null;
            boolean allowed = TaskEntity.STATUS_TODO.equals(from)
                    || TaskEntity.STATUS_PAUSED.equals(from)
                    || (TaskEntity.STATUS_IN_PROGRESS.equals(from) && !alreadyActive);
            if (!allowed) {
                return LifecycleResult.invalid(taskId, "start-not-allowed");
            }

            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_IN_PROGRESS;
            if (completion.startedAt == null || completion.startedAt.isEmpty()) {
                completion.startedAt = nowIso;
            }
            completion.completedAt = "";
            completion.cancelledAt = "";
            if (completion.estimatedMinutes == 0) {
                completion.estimatedMinutes = task.estimatedMinutes;
            }
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_IN_PROGRESS);

            TaskTimeSessionEntity session = TaskTimeSessionEntity.running(
                    taskId, dateIso, now, bootCountProvider.currentBootCount());
            session.createdAt = nowIso;
            long sessionId = sessionDao.insert(session);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_STARTED,
                    from, TaskEntity.STATUS_IN_PROGRESS, "", "", sessionId, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult pauseTaskSync(long taskId, LocalDate date, String reasonCode,
                                  String reasonText) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            TaskTimeSessionEntity active = sessionDao.getActiveForTaskSync(taskId, dateIso);

            if (TaskEntity.STATUS_PAUSED.equals(from)) {
                // Duplicate Pause: repair a stray active row without duplicating events.
                if (active != null) {
                    closeSession(active, now);
                }
                return LifecycleResult.success(taskId);
            }
            if (!TaskEntity.STATUS_IN_PROGRESS.equals(from) && active == null) {
                return LifecycleResult.invalid(taskId, "pause-not-allowed");
            }

            if (active != null) {
                closeSession(active, now);
            }
            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_PAUSED;
            completion.pausedAt = nowIso;
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_PAUSED);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_PAUSED,
                    from, TaskEntity.STATUS_PAUSED,
                    reasonCode == null ? "" : reasonCode,
                    reasonText == null ? "" : reasonText,
                    active == null ? 0L : active.id, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult resumeTaskSync(long taskId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            TaskTimeSessionEntity active = sessionDao.getActiveSync();
            boolean sameOccurrence = active != null && active.taskId == taskId
                    && dateIso.equals(active.occurrenceDate);

            if (sameOccurrence) {
                // Duplicate Resume, or recovery left the status in progress.
                return LifecycleResult.success(taskId);
            }
            if (!TaskEntity.STATUS_PAUSED.equals(from)
                    && !TaskEntity.STATUS_IN_PROGRESS.equals(from)) {
                return LifecycleResult.invalid(taskId, "resume-not-allowed");
            }
            if (active != null) {
                TaskEntity activeTask = taskDao.getByIdSync(active.taskId);
                return LifecycleResult.conflict(taskId, active.taskId,
                        activeTask == null ? "" : activeTask.title);
            }

            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_IN_PROGRESS;
            if (completion.startedAt == null || completion.startedAt.isEmpty()) {
                completion.startedAt = nowIso;
            }
            completion.completedAt = "";
            completion.cancelledAt = "";
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_IN_PROGRESS);

            TaskTimeSessionEntity session = TaskTimeSessionEntity.running(
                    taskId, dateIso, now, bootCountProvider.currentBootCount());
            session.createdAt = nowIso;
            long sessionId = sessionDao.insert(session);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_RESUMED,
                    from, TaskEntity.STATUS_IN_PROGRESS, "", "", sessionId, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult completeTaskSync(long taskId, LocalDate date, String note) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            if (TaskEntity.STATUS_DONE.equals(from)) {
                return LifecycleResult.success(taskId);
            }
            if (TaskEntity.STATUS_CANCELLED.equals(from)
                    || TaskEntity.STATUS_SKIPPED.equals(from)) {
                return LifecycleResult.invalid(taskId, "complete-not-allowed");
            }

            TaskTimeSessionEntity active = sessionDao.getActiveForTaskSync(taskId, dateIso);
            if (active != null) {
                closeSession(active, now);
            }
            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_DONE;
            completion.completedAt = nowIso;
            completion.cancelledAt = "";
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_DONE);

            String noteText = note == null ? "" : note.trim();
            if (!noteText.isEmpty()) {
                insertNote(taskId, dateIso, TaskNoteEntity.TYPE_COMPLETION,
                        noteText, nowIso);
            }
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_COMPLETED,
                    from, TaskEntity.STATUS_DONE, "", noteText,
                    active == null ? 0L : active.id, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult cancelTaskSync(long taskId, LocalDate date, String reasonCode,
                                   String reasonText) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            if (TaskEntity.STATUS_CANCELLED.equals(from)) {
                return LifecycleResult.success(taskId);
            }
            if (TaskEntity.STATUS_DONE.equals(from)
                    || TaskEntity.STATUS_SKIPPED.equals(from)) {
                return LifecycleResult.invalid(taskId, "cancel-not-allowed");
            }

            TaskTimeSessionEntity active = sessionDao.getActiveForTaskSync(taskId, dateIso);
            if (active != null) {
                closeSession(active, now);
            }
            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_CANCELLED;
            completion.cancelledAt = nowIso;
            completion.completedAt = "";
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_CANCELLED);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_CANCELLED,
                    from, TaskEntity.STATUS_CANCELLED,
                    reasonCode == null ? "" : reasonCode,
                    reasonText == null ? "" : reasonText,
                    active == null ? 0L : active.id, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult reopenTaskSync(long taskId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            if (TaskEntity.STATUS_TODO.equals(from)) {
                return LifecycleResult.success(taskId);
            }
            if (!TaskLifecycleRules.isTerminal(from)) {
                return LifecycleResult.invalid(taskId, "reopen-not-allowed");
            }

            TaskTimeSessionEntity active = sessionDao.getActiveForTaskSync(taskId, dateIso);
            if (active != null) {
                closeSession(active, now);
            }
            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_TODO;
            completion.completedAt = "";
            completion.cancelledAt = "";
            completion.reopenedAt = nowIso;
            completionDao.upsert(completion);
            taskDao.updateStatus(taskId, TaskEntity.STATUS_TODO);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_REOPENED,
                    from, TaskEntity.STATUS_TODO, "", "",
                    active == null ? 0L : active.id, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult skipTaskSync(long taskId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long now = System.currentTimeMillis();
        String nowIso = DateUtils.isoDateTimeFor(now);
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String from = effectiveStatus(task, existing);
            if (TaskLifecycleRules.isTerminal(from)) {
                // Never rewrite a completed, cancelled or already skipped occurrence.
                return LifecycleResult.success(taskId);
            }

            TaskTimeSessionEntity active = sessionDao.getActiveForTaskSync(taskId, dateIso);
            if (active != null) {
                closeSession(active, now);
            }
            TaskCompletionEntity completion = existing != null
                    ? existing : ensureCompletion(task, dateIso);
            completion.status = TaskEntity.STATUS_SKIPPED;
            completion.completedAt = "";
            completionDao.upsert(completion);
            // Skipping is occurrence-level; the task's latest-known status is not rewritten.
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_SKIPPED,
                    from, TaskEntity.STATUS_SKIPPED, "", "",
                    active == null ? 0L : active.id, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult setNextActionSync(long taskId, LocalDate date, String nextAction) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity completion = ensureCompletion(task, dateIso);
            String value = nextAction == null ? "" : nextAction.trim();
            if (value.equals(completion.nextAction)) {
                return LifecycleResult.success(taskId);
            }
            completion.nextAction = value;
            completionDao.upsert(completion);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_NOTE_ADDED,
                    "", "", TaskNoteEntity.TYPE_NEXT_ACTION, value, 0L,
                    DateUtils.nowIsoDateTime());
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult addNoteSync(long taskId, LocalDate date, String type, String content) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        String typeValue = normalizeNoteType(type);
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            return LifecycleResult.invalid(taskId, "empty-note");
        }
        return inTransaction(taskId, () -> {
            if (taskDao.getByIdSync(taskId) == null) {
                return LifecycleResult.notFound(taskId);
            }
            String nowIso = DateUtils.nowIsoDateTime();
            insertNote(taskId, dateIso, typeValue, text, nowIso);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_NOTE_ADDED,
                    "", "", typeValue, text, 0L, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult doLaterSync(long taskId, LocalDate date, LocalDateTime triggerAt,
                                String reasonCode, String reasonText) {
        if (triggerAt == null) {
            return LifecycleResult.invalid(taskId, "missing-trigger");
        }
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        long triggerMillis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        String nowIso = DateUtils.nowIsoDateTime();
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            for (TaskReminderEntity reminder : reminderDao.getForTaskSync(taskId)) {
                if (TaskReminderEntity.STATUS_SCHEDULED.equals(reminder.status)
                        && TaskReminderEntity.SOURCE_DO_LATER.equals(reminder.source)
                        && dateIso.equals(reminder.occurrenceDate)
                        && reminder.triggerAtEpochMillis == triggerMillis) {
                    return LifecycleResult.success(taskId);
                }
            }

            TaskPostponementEntity postponement = new TaskPostponementEntity();
            postponement.taskId = taskId;
            postponement.occurrenceDate = dateIso;
            postponement.kind = TaskPostponementEntity.KIND_REMINDER;
            postponement.fromAt = task.reminderTime == null || task.reminderTime.isEmpty()
                    ? "" : dateIso + "T" + task.reminderTime + ":00";
            postponement.toAt = triggerAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            postponement.reasonCode = reasonCode == null ? "" : reasonCode;
            postponement.reasonText = reasonText == null ? "" : reasonText;
            postponement.createdAt = nowIso;
            postponementDao.insert(postponement);

            TaskReminderEntity reminder = new TaskReminderEntity();
            reminder.taskId = taskId;
            reminder.occurrenceDate = dateIso;
            reminder.triggerAtEpochMillis = triggerMillis;
            reminder.reminderType = TaskEntity.REMINDER_ALARM.equals(task.reminderType)
                    ? TaskReminderEntity.REMINDER_ALARM
                    : TaskReminderEntity.REMINDER_NOTIFICATION;
            reminder.status = TaskReminderEntity.STATUS_SCHEDULED;
            reminder.source = TaskReminderEntity.SOURCE_DO_LATER;
            reminder.reasonCode = postponement.reasonCode;
            reminder.createdAt = nowIso;
            reminder.updatedAt = nowIso;
            reminderDao.insert(reminder);

            TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
            String status = effectiveStatus(task, existing);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_POSTPONED,
                    status, status, postponement.reasonCode, postponement.reasonText,
                    0L, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult dismissReminderSync(long taskId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        String nowIso = DateUtils.nowIsoDateTime();
        return inTransaction(taskId, () -> {
            if (taskDao.getByIdSync(taskId) == null) {
                return LifecycleResult.notFound(taskId);
            }
            boolean changed = false;
            for (TaskReminderEntity reminder : reminderDao.getForTaskSync(taskId)) {
                if (TaskReminderEntity.STATUS_SCHEDULED.equals(reminder.status)
                        && dateIso.equals(reminder.occurrenceDate)) {
                    reminderDao.updateStatus(reminder.id,
                            TaskReminderEntity.STATUS_DISMISSED, nowIso);
                    changed = true;
                }
            }
            if (changed) {
                TaskCompletionEntity existing = completionDao.getForDateSync(taskId, dateIso);
                String status = effectiveStatus(taskDao.getByIdSync(taskId), existing);
                logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_REMINDER_DISMISSED,
                        status, status, "", "", 0L, nowIso);
            }
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult correctSessionSync(long sessionId, long startMillis, long endMillis,
                                       String note) {
        if (startMillis < 0L || endMillis <= startMillis) {
            return LifecycleResult.invalid(0L, "invalid-range");
        }
        String noteText = note == null ? "" : note.trim();
        String nowIso = DateUtils.nowIsoDateTime();
        return inTransaction(0L, () -> {
            TaskTimeSessionEntity original = sessionDao.getByIdSync(sessionId);
            if (original == null) {
                return LifecycleResult.notFound(0L);
            }
            if (TaskTimeSessionEntity.STATE_RUNNING.equals(original.state)) {
                return LifecycleResult.invalid(original.taskId, "session-running");
            }
            if (original.supersededBySessionId > 0L) {
                TaskTimeSessionEntity replacement = sessionDao.getByIdSync(
                        original.supersededBySessionId);
                if (replacement != null
                        && replacement.startedAtEpochMillis == startMillis
                        && replacement.endedAtEpochMillis == endMillis
                        && noteText.equals(replacement.note)) {
                    return LifecycleResult.success(original.taskId);
                }
                return LifecycleResult.invalid(original.taskId, "already-corrected");
            }

            TaskTimeSessionEntity correction = TaskTimeSessionEntity.closed(
                    original.taskId, original.occurrenceDate, startMillis, endMillis,
                    TaskTimeSessionEntity.SOURCE_CORRECTION,
                    bootCountProvider.currentBootCount());
            correction.correctedSessionId = original.id;
            correction.note = noteText;
            correction.createdAt = nowIso;
            long correctionId = sessionDao.insert(correction);

            original.supersededBySessionId = correctionId;
            if (TaskTimeSessionEntity.STATE_CLOSED.equals(original.state)) {
                original.state = TaskTimeSessionEntity.STATE_CORRECTED;
            }
            sessionDao.update(original);
            logEvent(original.taskId, original.occurrenceDate,
                    TaskActivityEventEntity.TYPE_SESSION_CORRECTED,
                    "", "", TaskTimeSessionEntity.SOURCE_CORRECTION, noteText,
                    correctionId, nowIso);
            return LifecycleResult.success(original.taskId);
        });
    }

    LifecycleResult addManualSessionSync(long taskId, LocalDate date, long startMillis,
                                         long endMillis, String note) {
        if (endMillis <= startMillis) {
            return LifecycleResult.invalid(taskId, "invalid-range");
        }
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        String nowIso = DateUtils.nowIsoDateTime();
        return inTransaction(taskId, () -> {
            if (taskDao.getByIdSync(taskId) == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskTimeSessionEntity manual = TaskTimeSessionEntity.closed(
                    taskId, dateIso, startMillis, endMillis,
                    TaskTimeSessionEntity.SOURCE_MANUAL,
                    bootCountProvider.currentBootCount());
            manual.note = note == null ? "" : note.trim();
            manual.createdAt = nowIso;
            sessionDao.insert(manual);
            return LifecycleResult.success(taskId);
        });
    }

    LifecycleResult reviewOverdueSync(long taskId, LocalDate date, String reasonCode,
                                      String explanation, String action) {
        return reviewOverdueSync(taskId, date, reasonCode, explanation, action,
                null, null);
    }

    LifecycleResult reviewOverdueSync(long taskId, LocalDate date, String reasonCode,
                                      String explanation, String action,
                                      LocalDate rescheduleTo, String priority) {
        LocalDate target = date == null ? LocalDate.now() : date;
        String dateIso = target.toString();
        String nowIso = DateUtils.nowIsoDateTime();
        String actionValue = normalizeOverdueAction(action);
        if (TaskOverdueReviewEntity.ACTION_RESCHEDULE.equals(actionValue)
                && (rescheduleTo == null
                || rescheduleTo.isBefore(LocalDate.now())
                || !rescheduleTo.isAfter(target))) {
            return LifecycleResult.invalid(taskId, "invalid-reschedule-date");
        }
        if (TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY.equals(actionValue)
                && !isValidPriority(priority)) {
            return LifecycleResult.invalid(taskId, "invalid-priority");
        }
        return inTransaction(taskId, () -> {
            TaskEntity task = taskDao.getByIdSync(taskId);
            if (task == null) {
                return LifecycleResult.notFound(taskId);
            }
            TaskCompletionEntity completion = completionDao.getForDateSync(taskId, dateIso);
            if (completion == null) {
                completion = ensureCompletion(task, dateIso);
            }
            // The unique row is the no-repeat guard. A second call is a no-op so the
            // chosen action is never applied twice.
            if (overdueReviewDao.existsForOccurrence(taskId, dateIso)) {
                return LifecycleResult.success(taskId);
            }

            String promptedAt = completion.overduePromptedAt.isEmpty()
                    ? nowIso : completion.overduePromptedAt;
            TaskOverdueReviewEntity review = new TaskOverdueReviewEntity();
            review.taskId = taskId;
            review.occurrenceDate = dateIso;
            review.promptedAt = promptedAt;
            review.reasonCode = reasonCode == null ? "" : reasonCode;
            review.explanation = explanation == null ? "" : explanation;
            review.action = actionValue;
            review.decidedAt = nowIso;
            overdueReviewDao.upsert(review);

            if (completion.overduePromptedAt.isEmpty()) {
                completion.overduePromptedAt = promptedAt;
                completionDao.upsert(completion);
            }

            String fromStatus = effectiveStatus(task, completion);
            if (TaskOverdueReviewEntity.ACTION_CANCEL.equals(actionValue)) {
                if (!TaskLifecycleRules.isTerminal(fromStatus)) {
                    TaskTimeSessionEntity active =
                            sessionDao.getActiveForTaskSync(taskId, dateIso);
                    if (active != null) {
                        closeSession(active, System.currentTimeMillis());
                    }
                    completion.status = TaskEntity.STATUS_CANCELLED;
                    completion.cancelledAt = nowIso;
                    completion.completedAt = "";
                    completionDao.upsert(completion);
                    taskDao.updateStatus(taskId, TaskEntity.STATUS_CANCELLED);
                    logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_CANCELLED,
                            fromStatus, TaskEntity.STATUS_CANCELLED,
                            reasonCode == null ? "" : reasonCode,
                            explanation == null ? "" : explanation,
                            active == null ? 0L : active.id, nowIso);
                }
            } else if (TaskOverdueReviewEntity.ACTION_RESCHEDULE.equals(actionValue)) {
                TaskTimeSessionEntity active =
                        sessionDao.getActiveForTaskSync(taskId, dateIso);
                if (active != null) {
                    closeSession(active, System.currentTimeMillis());
                }
                String previousDue = task.dueDate == null ? "" : task.dueDate.trim();
                if (task.originalDueDate == null
                        || task.originalDueDate.trim().isEmpty()) {
                    task.originalDueDate = previousDue.isEmpty()
                            ? dateIso : previousDue;
                }
                if (!TaskLifecycleRules.isTerminal(fromStatus)) {
                    completion.status = TaskEntity.STATUS_SKIPPED;
                    completionDao.upsert(completion);
                }
                task.startDate = rescheduleTo.toString();
                task.dueDate = rescheduleTo.toString();
                // The moved occurrence starts fresh on the new date.
                task.status = TaskEntity.STATUS_TODO;
                taskDao.update(task);

                TaskPostponementEntity postponement = new TaskPostponementEntity();
                postponement.taskId = taskId;
                postponement.occurrenceDate = dateIso;
                postponement.kind = TaskPostponementEntity.KIND_DEADLINE;
                postponement.fromAt = previousDue.isEmpty() ? dateIso : previousDue;
                postponement.toAt = rescheduleTo.toString();
                postponement.reasonCode = reasonCode == null ? "" : reasonCode;
                postponement.reasonText = explanation == null ? "" : explanation;
                postponement.createdAt = nowIso;
                postponementDao.insert(postponement);

                logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_DEADLINE_CHANGED,
                        fromStatus, effectiveStatus(task, completion),
                        reasonCode == null ? "" : reasonCode,
                        explanation == null ? "" : explanation, 0L, nowIso);
            } else if (TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY.equals(actionValue)) {
                task.priority = normalizePriority(priority);
                taskDao.update(task);
            }

            String toStatus = effectiveStatus(task, completion);
            logEvent(taskId, dateIso, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED,
                    fromStatus, toStatus, actionValue,
                    explanation == null ? "" : explanation, 0L, nowIso);
            return LifecycleResult.success(taskId);
        });
    }

    // --------------------------------------------------------------- read side

    public ActiveTimer getActiveTimerSync() {
        TaskTimeSessionEntity active = sessionDao.getActiveSync();
        if (active == null) {
            return null;
        }
        TaskEntity task = taskDao.getByIdSync(active.taskId);
        if (task == null) {
            return null;
        }
        TaskCompletionEntity completion = completionDao.getForDateSync(
                active.taskId, active.occurrenceDate);
        // One-shot snapshot for callers that ask for the timer once. The Home card does
        // not use this value: it advances from a monotonic anchor in HomeViewModel.
        long elapsed = Math.max(0L, System.currentTimeMillis() - active.startedAtEpochMillis);
        return ActiveTimer.from(active, task,
                completion == null ? "" : completion.nextAction, elapsed);
    }

    /**
     * Oldest past occurrence that still has no overdue decision. Call from a background
     * thread; the scan is bounded to 366 days per task.
     */
    public OverdueReviewCandidate firstUnreviewedOverdue() {
        LocalDate today = LocalDate.now();
        List<TaskEntity> tasks = taskDao.getActiveSync();
        Map<Long, Map<String, TaskCompletionEntity>> index =
                ProgressCalculator.indexCompletions(completionDao.getAllSync());
        OverdueReviewCandidate best = null;
        LocalDate earliest = today.minusDays(366);

        for (TaskEntity task : tasks) {
            LocalDate start = DateUtils.parseDate(task.startDate);
            LocalDate lower = start == null ? today.minusDays(30) : start;
            if (lower.isBefore(earliest)) {
                lower = earliest;
            }
            if (!lower.isBefore(today)) {
                continue;
            }
            Map<String, TaskCompletionEntity> byDate = index.get(task.id);
            for (LocalDate date = lower; date.isBefore(today); date = date.plusDays(1)) {
                if (!ScheduleEngine.isScheduledOn(task, date)) {
                    continue;
                }
                TaskCompletionEntity completion = byDate == null
                        ? null : byDate.get(date.toString());
                String status = effectiveStatus(task, completion);
                if (TaskLifecycleRules.isTerminal(status)) {
                    continue;
                }
                if (overdueReviewDao.existsForOccurrence(task.id, date.toString())) {
                    continue;
                }
                if (best == null
                        || date.isBefore(best.occurrenceDate)
                        || (date.equals(best.occurrenceDate) && task.id < best.taskId)) {
                    best = new OverdueReviewCandidate(task.id, task.title,
                            task.categoryId, date,
                            ChronoUnit.DAYS.between(date, today));
                }
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- helpers

    private LifecycleResult inTransaction(long taskId, Callable<LifecycleResult> work) {
        try {
            return database.runInTransaction(() -> {
                try {
                    return work.call();
                } catch (RuntimeException runtime) {
                    throw runtime;
                } catch (Exception checked) {
                    throw new IllegalStateException(checked);
                }
            });
        } catch (SQLiteConstraintException conflict) {
            // Another writer won the single active-slot race. The rollback above means
            // no completion, event or status change from this attempt survives.
            TaskTimeSessionEntity active = sessionDao.getActiveSync();
            if (active == null) {
                return LifecycleResult.conflict(taskId, 0L, "");
            }
            TaskEntity activeTask = taskDao.getByIdSync(active.taskId);
            return LifecycleResult.conflict(taskId, active.taskId,
                    activeTask == null ? "" : activeTask.title);
        } catch (Exception failure) {
            return LifecycleResult.invalid(taskId,
                    failure.getMessage() == null ? "transaction-failed" : failure.getMessage());
        }
    }

    private TaskCompletionEntity ensureCompletion(TaskEntity task, String dateIso) {
        TaskCompletionEntity completion = completionDao.getForDateSync(task.id, dateIso);
        if (completion == null) {
            completion = new TaskCompletionEntity(
                    task.id, dateIso, TaskEntity.STATUS_TODO, "");
            completion.estimatedMinutes = task.estimatedMinutes;
            completion.id = completionDao.upsert(completion);
        }
        return completion;
    }

    private String effectiveStatus(TaskEntity task, TaskCompletionEntity completion) {
        if (completion != null && completion.status != null
                && !completion.status.trim().isEmpty()) {
            return safeStatus(completion.status);
        }
        if (task != null && !task.isRecurring()) {
            return safeStatus(task.status);
        }
        return TaskEntity.STATUS_TODO;
    }

    private static String safeStatus(String status) {
        if (status != null) {
            String value = status.trim();
            if (TaskEntity.STATUS_TODO.equals(value)
                    || TaskEntity.STATUS_IN_PROGRESS.equals(value)
                    || TaskEntity.STATUS_PAUSED.equals(value)
                    || TaskEntity.STATUS_DONE.equals(value)
                    || TaskEntity.STATUS_CANCELLED.equals(value)
                    || TaskEntity.STATUS_SKIPPED.equals(value)) {
                return value;
            }
        }
        return TaskEntity.STATUS_TODO;
    }

    private void pauseForSwitch(TaskTimeSessionEntity active, long now, String nowIso) {
        closeSession(active, now);
        TaskEntity previousTask = taskDao.getByIdSync(active.taskId);
        if (previousTask == null) {
            return;
        }
        TaskCompletionEntity existing = completionDao.getForDateSync(
                active.taskId, active.occurrenceDate);
        String from = effectiveStatus(previousTask, existing);
        if (TaskLifecycleRules.isTerminal(from)) {
            return;
        }
        TaskCompletionEntity completion = existing != null
                ? existing : ensureCompletion(previousTask, active.occurrenceDate);
        completion.status = TaskEntity.STATUS_PAUSED;
        completion.pausedAt = nowIso;
        completionDao.upsert(completion);
        taskDao.updateStatus(previousTask.id, TaskEntity.STATUS_PAUSED);
        if (!TaskEntity.STATUS_PAUSED.equals(from)) {
            logEvent(active.taskId, active.occurrenceDate,
                    TaskActivityEventEntity.TYPE_PAUSED,
                    from, TaskEntity.STATUS_PAUSED, "SWITCHING", "",
                    active.id, nowIso);
        }
    }

    private void closeSession(TaskTimeSessionEntity session, long now) {
        long end = Math.max(now, session.startedAtEpochMillis);
        long duration = TimeTrackingEngine.durationSeconds(
                session.startedAtEpochMillis, end);
        // Conditional update: an already closed row is never closed twice.
        sessionDao.close(session.id, TaskTimeSessionEntity.STATE_CLOSED, end, duration);
    }

    private void insertNote(long taskId, String dateIso, String type, String content,
                            String nowIso) {
        TaskNoteEntity note = new TaskNoteEntity();
        note.taskId = taskId;
        note.occurrenceDate = dateIso == null ? "" : dateIso;
        note.type = normalizeNoteType(type);
        note.content = content;
        note.createdAt = nowIso;
        note.updatedAt = nowIso;
        taskNoteDao.insert(note);
    }

    private void logEvent(long taskId, String dateIso, String type, String from,
                          String to, String reasonCode, String reasonText,
                          long sessionId, String nowIso) {
        TaskActivityEventEntity event = new TaskActivityEventEntity();
        event.taskId = taskId;
        event.occurrenceDate = dateIso == null ? "" : dateIso;
        event.type = type;
        event.fromStatus = from == null ? "" : from;
        event.toStatus = to == null ? "" : to;
        event.reasonCode = reasonCode == null ? "" : reasonCode;
        event.reasonText = reasonText == null ? "" : reasonText;
        event.sessionId = sessionId;
        event.createdAt = nowIso;
        eventDao.insert(event);
    }

    private static String normalizeNoteType(String type) {
        if (type == null) {
            return TaskNoteEntity.TYPE_PROGRESS;
        }
        String value = type.trim();
        if (TaskNoteEntity.TYPE_PROGRESS.equals(value)
                || TaskNoteEntity.TYPE_BLOCKER.equals(value)
                || TaskNoteEntity.TYPE_IMPORTANT.equals(value)
                || TaskNoteEntity.TYPE_DELAY_REASON.equals(value)
                || TaskNoteEntity.TYPE_NEXT_ACTION.equals(value)
                || TaskNoteEntity.TYPE_COMPLETION.equals(value)) {
            return value;
        }
        return TaskNoteEntity.TYPE_PROGRESS;
    }

    private static String normalizeOverdueAction(String action) {
        if (action == null) {
            return TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE;
        }
        String value = action.trim();
        if (TaskOverdueReviewEntity.ACTION_RESCHEDULE.equals(value)
                || TaskOverdueReviewEntity.ACTION_BREAK_DOWN.equals(value)
                || TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY.equals(value)
                || TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE.equals(value)
                || TaskOverdueReviewEntity.ACTION_CANCEL.equals(value)) {
            return value;
        }
        return TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE;
    }

    private static boolean isValidPriority(String priority) {
        if (priority == null) {
            return false;
        }
        String value = priority.trim();
        return TaskEntity.PRIORITY_LOW.equals(value)
                || TaskEntity.PRIORITY_NORMAL.equals(value)
                || TaskEntity.PRIORITY_HIGH.equals(value);
    }

    private static String normalizePriority(String priority) {
        return isValidPriority(priority)
                ? priority.trim() : TaskEntity.PRIORITY_NORMAL;
    }

    private void refreshAfter(LifecycleResult result) {
        if (result != null && result.isSuccess()) {
            TodayWidgetProvider.refresh(appContext);
        }
    }

    private void postResult(Callback<LifecycleResult> callback, LifecycleResult result) {
        if (callback != null) {
            mainThread.post(() -> callback.onSuccess(result));
        }
    }

    /** Kept for future report screens; no UI reads it yet. */
    public DailyReviewDao dailyReviewDao() {
        return dailyReviewDao;
    }
}

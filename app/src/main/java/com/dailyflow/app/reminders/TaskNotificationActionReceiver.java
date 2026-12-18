package com.dailyflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the direct lifecycle actions offered by a task reminder notification.
 *
 * <p>Pause and Complete take effect immediately: no reason or note sheet is opened first.
 * Every broadcast acquires a {@code goAsync()} result before it is validated, and every
 * path finishes it: unsupported actions, incomplete intents, repository callbacks,
 * cleanup failures and synchronous exceptions. The process is never left with an
 * unfinished broadcast.</p>
 */
public class TaskNotificationActionReceiver extends BroadcastReceiver {

    public static final String ACTION_START = "com.dailyflow.app.action.TASK_START";
    public static final String ACTION_RESUME = "com.dailyflow.app.action.TASK_RESUME";
    public static final String ACTION_PAUSE = "com.dailyflow.app.action.TASK_PAUSE";
    public static final String ACTION_COMPLETE = "com.dailyflow.app.action.TASK_COMPLETE";

    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_DATE = "extra_date";

    private final TaskLifecycleRepository injectedRepository;

    public TaskNotificationActionReceiver() {
        this(null);
    }

    /** Test seam so a receiver test can use an in-memory database. */
    TaskNotificationActionReceiver(TaskLifecycleRepository repository) {
        this.injectedRepository = repository;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        // Acquire the result first so every early return and failure below has exactly
        // one place to finish it. Acquiring before validation avoids two completion
        // paths that can drift apart.
        PendingResult pendingResult = goAsync();
        Completion completion = new Completion(pendingResult);
        try {
            if (intent == null || !isSupported(intent.getAction())) {
                completion.finish();
                return;
            }
            long taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L);
            LocalDate date = DateUtils.parseDate(intent.getStringExtra(EXTRA_DATE));
            if (taskId <= 0 || date == null) {
                completion.finish();
                return;
            }

            Context appContext = context.getApplicationContext();
            Context actionContext = appContext == null ? context : appContext;
            TaskLifecycleRepository repository = injectedRepository != null
                    ? injectedRepository
                    : TaskLifecycleRepository.getInstance(actionContext);
            dispatch(repository, intent.getAction(), taskId, date,
                    completion.callback(actionContext, taskId));
        } catch (RuntimeException failure) {
            // A synchronous failure must not leave the broadcast unfinished.
            completion.finish();
        }
    }

    /**
     * Package-private so the receiver test can force the synchronous failure path.
     */
    void dispatch(TaskLifecycleRepository repository, String action,
                  long taskId, LocalDate date, Callback<LifecycleResult> callback) {
        if (ACTION_START.equals(action)) {
            repository.startTask(taskId, date, false, callback);
        } else if (ACTION_RESUME.equals(action)) {
            repository.resumeTask(taskId, date, callback);
        } else if (ACTION_PAUSE.equals(action)) {
            repository.pauseTask(taskId, date, callback);
        } else if (ACTION_COMPLETE.equals(action)) {
            repository.completeTask(taskId, date, callback);
        } else {
            callback.onError("Unsupported action: " + action);
        }
    }

    private static boolean isSupported(String action) {
        return ACTION_START.equals(action)
                || ACTION_RESUME.equals(action)
                || ACTION_PAUSE.equals(action)
                || ACTION_COMPLETE.equals(action);
    }

    private static final class Completion {

        private final PendingResult pendingResult;
        private final AtomicBoolean finished = new AtomicBoolean(false);

        Completion(PendingResult pendingResult) {
            this.pendingResult = pendingResult;
        }

        Callback<LifecycleResult> callback(Context context, long taskId) {
            return new Callback<LifecycleResult>() {
                @Override
                public void onSuccess(LifecycleResult result) {
                    try {
                        if (result != null && result.isSuccess()) {
                            NotificationHelper.cancel(context, taskId);
                        }
                    } finally {
                        // Cancelling the notification is best-effort; finish must still
                        // happen if it throws.
                        finish();
                    }
                }

                @Override
                public void onError(String message) {
                    finish();
                }
            };
        }

        void finish() {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            // goAsync() is absent when a test invokes the receiver directly.
            if (pendingResult != null) {
                pendingResult.finish();
            }
        }
    }
}

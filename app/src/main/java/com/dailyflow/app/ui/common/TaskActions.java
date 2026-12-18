package com.dailyflow.app.ui.common;

import android.app.Activity;
import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.utils.TaskLifecycleRules;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared task overflow menu: status changes, favorites, category moves and deletion.
 */
public final class TaskActions {

    public interface Listener {
        void onEdit(TaskWithCategory item);

        void onSetStatus(TaskWithCategory item, String status);

        void onToggleFavorite(TaskWithCategory item);

        void onChangeCategory(TaskWithCategory item, long categoryId);

        void onDelete(TaskWithCategory item);

        default void onSkipToday(TaskWithCategory item) {
        }

        default void onPauseHabit(TaskWithCategory item, java.time.LocalDate resumeDate) {
        }

        default void onAddNote(TaskWithCategory item) {
        }

        default void onShowTimeline(TaskWithCategory item) {
        }

        /** Group routing actions offered on routed-task rows. */
        public interface GroupListener {
            void onUnroute(TaskEntity task);
        }
    }

    private TaskActions() {
    }

    public static void showOptions(Activity activity, TaskWithCategory item,
                                   List<CategoryEntity> categories, Listener listener) {
        if (activity == null || activity.isFinishing() || item == null) {
            return;
        }
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(activity.getString(R.string.edit));
        actions.add(() -> listener.onEdit(item));

        // The card's primary button handles Start/Pause/Resume/Reopen, so the overflow
        // only offers the remaining state changes that the lifecycle rules allow.
        if (TaskLifecycleRules.canTransition(item.status, TaskLifecycleRules.ACTION_COMPLETE)) {
            labels.add(activity.getString(R.string.complete_task));
            actions.add(() -> listener.onSetStatus(item, TaskEntity.STATUS_DONE));
        }
        if (TaskLifecycleRules.canTransition(item.status, TaskLifecycleRules.ACTION_CANCEL)) {
            labels.add(activity.getString(R.string.cancel_task));
            actions.add(() -> listener.onSetStatus(item, TaskEntity.STATUS_CANCELLED));
        }

        if (item.scheduledToday && !TaskLifecycleRules.isTerminal(item.status)) {
            labels.add(activity.getString(R.string.skip_today));
            actions.add(() -> listener.onSkipToday(item));
        }
        if (item.task.isRecurring()) {
            boolean paused = item.task.pausedUntil != null
                    && !item.task.pausedUntil.isEmpty()
                    && com.dailyflow.app.utils.ScheduleEngine.isPausedOn(
                    item.task, java.time.LocalDate.now());
            labels.add(activity.getString(paused
                    ? R.string.resume_habit : R.string.pause_habit));
            actions.add(() -> {
                if (paused) {
                    listener.onPauseHabit(item, null);
                } else {
                    showPausePicker(activity, item, listener);
                }
            });
        }

        labels.add(activity.getString(R.string.add_note));
        actions.add(() -> listener.onAddNote(item));

        labels.add(activity.getString(R.string.task_history));
        actions.add(() -> listener.onShowTimeline(item));

        labels.add(activity.getString(item.task.isFavorite
                ? R.string.unfavorite : R.string.favorite));
        actions.add(() -> listener.onToggleFavorite(item));

        labels.add(activity.getString(R.string.change_category));
        actions.add(() -> showCategoryPicker(activity, item, categories, listener));

        labels.add(activity.getString(R.string.archive_task));
        actions.add(() -> confirmDelete(activity, item, listener));

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.task_options)
                .setItems(labels.toArray(new String[0]),
                        (dialog, which) -> actions.get(which).run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static void showCategoryPicker(Activity activity, TaskWithCategory item,
                                           List<CategoryEntity> categories,
                                           Listener listener) {
        if (categories == null || categories.isEmpty()) {
            return;
        }
        String[] names = new String[categories.size()];
        for (int i = 0; i < categories.size(); i++) {
            names[i] = categories.get(i).name;
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.move_tasks_title)
                .setItems(names, (dialog, which) -> {
                    CategoryEntity target = categories.get(which);
                    if (target.id != item.task.categoryId) {
                        listener.onChangeCategory(item, target.id);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static void showPausePicker(Activity activity, TaskWithCategory item,
                                        Listener listener) {
        String[] labels = {
                activity.getString(R.string.pause_week),
                activity.getString(R.string.pause_month),
                activity.getString(R.string.pause_indefinite)
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pause_habit)
                .setItems(labels, (dialog, which) -> {
                    java.time.LocalDate resume;
                    if (which == 0) {
                        resume = java.time.LocalDate.now().plusWeeks(1);
                    } else if (which == 1) {
                        resume = java.time.LocalDate.now().plusMonths(1);
                    } else {
                        resume = java.time.LocalDate.of(9999, 12, 31);
                    }
                    listener.onPauseHabit(item, resume);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public static void confirmDelete(Activity activity, TaskWithCategory item, Listener listener) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.archive_task_title)
                .setMessage(activity.getString(R.string.archive_task_message, item.task.title))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.archive_task_confirm,
                        (dialog, which) -> listener.onDelete(item))
                .show();
    }

    public static void confirmDelete(Context context, String title, Runnable onConfirm) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.archive_task_title)
                .setMessage(context.getString(R.string.archive_task_message, title))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.archive_task_confirm,
                        (dialog, which) -> onConfirm.run())
                .show();
    }

    /** Overflow menu for a routed task inside a group page: unroute back to normal tasks. */
    public static void showGroupOptions(Activity activity, TaskEntity task,
                                        GroupListener listener) {
        if (activity == null || activity.isFinishing() || task == null || listener == null) {
            return;
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.task_options)
                .setItems(new String[]{
                        activity.getString(R.string.unroute_from_group)
                }, (dialog, which) -> listener.onUnroute(task))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}

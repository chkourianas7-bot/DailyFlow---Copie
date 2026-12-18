package com.dailyflow.app.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;

import java.util.Locale;

public final class UiUtils {

    private UiUtils() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static void showMessage(View anchor, CharSequence message) {
        if (anchor != null) {
            Snackbar.make(anchor, message, Snackbar.LENGTH_SHORT).show();
        }
    }

    public static void setStatusIcon(Context context, ImageView view, String status) {
        int color;
        int icon;
        if (TaskEntity.STATUS_DONE.equals(status)) {
            icon = R.drawable.ic_status_done;
            color = ContextCompat.getColor(context, R.color.df_status_done);
        } else if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            icon = R.drawable.ic_status_progress;
            color = ContextCompat.getColor(context, R.color.df_status_progress);
        } else if (TaskEntity.STATUS_PAUSED.equals(status)) {
            icon = R.drawable.ic_status_todo;
            color = ContextCompat.getColor(context, R.color.df_blue);
        } else if (TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)) {
            icon = R.drawable.ic_status_todo;
            color = ContextCompat.getColor(context, R.color.df_text_secondary);
        } else {
            icon = R.drawable.ic_status_todo;
            color = ContextCompat.getColor(context, R.color.df_status_todo);
        }
        view.setImageResource(icon);
        ImageViewCompat.setImageTintList(view, ColorStateList.valueOf(color));
        view.setContentDescription(context.getString(R.string.cd_task_status,
                statusLabel(context, status)));
    }

    public static String statusLabel(Context context, String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return context.getString(R.string.completed);
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return context.getString(R.string.in_progress);
        }
        if (TaskEntity.STATUS_PAUSED.equals(status)) {
            return context.getString(R.string.status_paused);
        }
        if (TaskEntity.STATUS_CANCELLED.equals(status)) {
            return context.getString(R.string.status_cancelled);
        }
        if (TaskEntity.STATUS_SKIPPED.equals(status)) {
            return context.getString(R.string.status_skipped);
        }
        return context.getString(R.string.to_do);
    }

    /**
     * Primary card action for the current occurrence status. The same mapping drives
     * the button label and the adapter test that guards action availability.
     */
    public static String primaryActionLabel(Context context, String status) {
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return context.getString(R.string.pause_task);
        }
        if (TaskEntity.STATUS_PAUSED.equals(status)) {
            return context.getString(R.string.resume_task);
        }
        if (TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)) {
            return context.getString(R.string.reopen_task);
        }
        return context.getString(R.string.start_task);
    }

    public static int statusColor(Context context, String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_status_done);
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_status_progress);
        }
        if (TaskEntity.STATUS_PAUSED.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_blue);
        }
        if (TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_text_secondary);
        }
        return ContextCompat.getColor(context, R.color.df_status_todo);
    }

    /** Soft container colour behind the status pill. */
    public static int statusContainerColor(Context context, String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_primary_container);
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_yellow_container);
        }
        if (TaskEntity.STATUS_PAUSED.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_blue_container);
        }
        if (TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)) {
            return ContextCompat.getColor(context, R.color.df_surface_alt);
        }
        return ContextCompat.getColor(context, R.color.df_purple_container);
    }

    /** Cancelled and skipped occurrences stay visible but use muted text. */
    public static boolean isMutedStatus(String status) {
        return TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status);
    }

    public static void setCategoryIcon(Context context, ImageView iconView, View container,
                                       CategoryEntity category) {
        if (category == null) {
            return;
        }
        int color = IconUtils.parseColor(category.color,
                ContextCompat.getColor(context, R.color.df_primary));
        iconView.setImageResource(IconUtils.iconRes(category.icon));
        ImageViewCompat.setImageTintList(iconView, ColorStateList.valueOf(color));
        if (container != null) {
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(IconUtils.withAlpha(color, 0.16f));
            container.setBackground(background);
        }
    }

    public static void tintCircle(View view, int color, float alpha) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(IconUtils.withAlpha(color, alpha));
        view.setBackground(background);
    }

    public static void setProgress(LinearProgressIndicator indicator, int percent) {
        indicator.setProgressCompat(Math.max(0, Math.min(100, percent)), true);
    }

    public static String initials(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                .toUpperCase(Locale.ROOT);
    }

    public static void setTextOrGone(TextView view, String text) {
        if (text == null || text.isEmpty()) {
            view.setVisibility(View.GONE);
        } else {
            view.setVisibility(View.VISIBLE);
            view.setText(text);
        }
    }
}

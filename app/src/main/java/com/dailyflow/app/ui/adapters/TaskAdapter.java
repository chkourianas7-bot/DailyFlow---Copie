package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.TaskViewHolder> {

    public interface Listener {
        void onTaskClick(TaskWithCategory item);

        void onStatusClick(TaskWithCategory item);

        void onFavoriteClick(TaskWithCategory item);

        void onMoreClick(TaskWithCategory item, View anchor);

        /** Long-press anywhere on the row; pages use this for a quick delete confirmation. */
        void onTaskLongClick(TaskWithCategory item);

        /** Start, pause, resume or reopen the occurrence shown on the card. */
        default void onPrimaryAction(TaskWithCategory item) {
        }

        default void onAddNote(TaskWithCategory item) {
        }

        default void onShowTimeline(TaskWithCategory item) {
        }
    }

    private final List<TaskWithCategory> items = new ArrayList<>();
    private final Listener listener;
    private boolean showActions = true;

    public TaskAdapter(Listener listener) {
        this.listener = listener;
    }

    /** Home shows a compact row; the Tasks screen shows favourite and overflow actions. */
    public void setShowActions(boolean showActions) {
        this.showActions = showActions;
    }

    public void submit(List<TaskWithCategory> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    /** Task at a row, or null when the position is out of range. */
    public TaskWithCategory itemAt(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    @NonNull
    @Override
    public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
        holder.bind(items.get(position), listener, showActions);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class TaskViewHolder extends RecyclerView.ViewHolder {

        private final TextView title;
        private final TextView subtitle;
        private final TextView overdue;
        private final TextView pill;
        private final ImageButton status;
        private final ImageButton favorite;
        private final ImageButton more;
        private final MaterialButton primaryAction;

        public TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.task_title);
            subtitle = itemView.findViewById(R.id.task_subtitle);
            overdue = itemView.findViewById(R.id.task_overdue);
            pill = itemView.findViewById(R.id.task_pill);
            status = itemView.findViewById(R.id.task_status);
            favorite = itemView.findViewById(R.id.task_favorite);
            more = itemView.findViewById(R.id.task_more);
            primaryAction = itemView.findViewById(R.id.task_primary_action);
        }

        public void bind(TaskWithCategory item, Listener listener, boolean showActions) {
            Context context = itemView.getContext();
            title.setText(item.task.title);

            StringBuilder subtitleText = new StringBuilder();
            if (TaskEntity.PRIORITY_HIGH.equals(item.task.priority)) {
                subtitleText.append(context.getString(R.string.priority_high)).append(" · ");
            } else if (TaskEntity.PRIORITY_LOW.equals(item.task.priority)) {
                subtitleText.append(context.getString(R.string.priority_low)).append(" · ");
            }
            subtitleText.append(item.categoryName());
            if (item.task.reminderEnabled && item.task.reminderTime != null
                    && !item.task.reminderTime.isEmpty()) {
                subtitleText.append(" · ").append(DateUtils.formatTime(item.task.reminderTime));
            } else {
                subtitleText.append(" · ").append(context.getString(R.string.any_time));
            }
            if (item.subtaskTotal > 0) {
                subtitleText.append(" · ").append(context.getString(
                        R.string.subtask_progress, item.subtaskDone, item.subtaskTotal));
            }
            subtitle.setText(subtitleText);

            if (item.overdue) {
                overdue.setVisibility(View.VISIBLE);
                overdue.setText(context.getString(R.string.overdue_on,
                        DateUtils.formatMonthDay(item.displayDate)));
            } else {
                overdue.setVisibility(View.GONE);
            }

            boolean done = TaskEntity.STATUS_DONE.equals(item.status);
            boolean muted = UiUtils.isMutedStatus(item.status);
            int flags = title.getPaintFlags();
            if (done) {
                title.setPaintFlags(flags | Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ContextCompat.getColor(context, R.color.df_text_secondary));
            } else if (muted) {
                title.setPaintFlags(flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ContextCompat.getColor(context, R.color.df_text_secondary));
            } else {
                title.setPaintFlags(flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ContextCompat.getColor(context, R.color.df_text_primary));
            }

            pill.setText(UiUtils.statusLabel(context, item.status));
            pill.setTextColor(ContextCompat.getColor(context,
                    muted ? R.color.df_text_secondary : R.color.df_text_primary));
            pill.setBackgroundTintList(ColorStateList.valueOf(
                    UiUtils.statusContainerColor(context, item.status)));

            favorite.setVisibility(showActions ? View.VISIBLE : View.GONE);
            more.setVisibility(showActions ? View.VISIBLE : View.GONE);

            UiUtils.setStatusIcon(context, status, item.status);
            status.setOnClickListener(view -> listener.onStatusClick(item));

            primaryAction.setText(UiUtils.primaryActionLabel(context, item.status));
            primaryAction.setOnClickListener(view -> listener.onPrimaryAction(item));

            favorite.setImageResource(item.task.isFavorite
                    ? R.drawable.ic_star : R.drawable.ic_star_border);
            ImageViewCompat.setImageTintList(favorite, ColorStateList.valueOf(
                    ContextCompat.getColor(context, item.task.isFavorite
                            ? R.color.df_status_progress : R.color.df_text_secondary)));
            favorite.setContentDescription(context.getString(item.task.isFavorite
                    ? R.string.cd_unfavorite : R.string.cd_favorite));
            favorite.setOnClickListener(view -> listener.onFavoriteClick(item));

            more.setOnClickListener(view -> listener.onMoreClick(item, view));
            itemView.setOnClickListener(view -> listener.onTaskClick(item));
            itemView.setOnLongClickListener(view -> {
                listener.onTaskLongClick(item);
                return true;
            });
        }
    }
}

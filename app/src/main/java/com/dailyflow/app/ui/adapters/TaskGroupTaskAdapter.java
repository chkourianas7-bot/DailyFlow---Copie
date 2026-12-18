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
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.utils.DateUtils;

import java.util.ArrayList;
import java.util.List;

/** Adapter for the routed tasks shown inside a task group detail page. */
public class TaskGroupTaskAdapter
        extends RecyclerView.Adapter<TaskGroupTaskAdapter.TaskViewHolder> {

    public interface Listener {
        void onTaskClick(TaskEntity task);

        void onUnrouteClick(TaskEntity task);

        void onMoreClick(TaskEntity task, View anchor);
    }

    private final List<TaskEntity> items = new ArrayList<>();
    private final Listener listener;

    public TaskGroupTaskAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<TaskEntity> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    public TaskEntity itemAt(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_task_group_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    public static class TaskViewHolder extends RecyclerView.ViewHolder {

        private final TextView title;
        private final TextView subtitle;
        private final ImageButton unroute;
        private final ImageButton more;

        public TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.group_task_title);
            subtitle = itemView.findViewById(R.id.group_task_subtitle);
            unroute = itemView.findViewById(R.id.group_task_unroute);
            more = itemView.findViewById(R.id.group_task_more);
        }

        public void bind(TaskEntity task, Listener listener) {
            Context context = itemView.getContext();
            title.setText(task.title);

            StringBuilder subtitleText = new StringBuilder();
            subtitleText.append(task.categoryId > 0 ? "" : "");
            if (task.reminderEnabled && task.reminderTime != null
                    && !task.reminderTime.isEmpty()) {
                subtitleText.append(DateUtils.formatTime(task.reminderTime));
            } else {
                subtitleText.append(context.getString(R.string.any_time));
            }
            subtitle.setText(subtitleText);

            boolean done = TaskEntity.STATUS_DONE.equals(task.status);
            int flags = title.getPaintFlags();
            if (done) {
                title.setPaintFlags(flags | Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ContextCompat.getColor(context, R.color.df_text_secondary));
            } else {
                title.setPaintFlags(flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ContextCompat.getColor(context, R.color.df_text_primary));
            }

            unroute.setOnClickListener(v -> listener.onUnrouteClick(task));
            more.setOnClickListener(v -> listener.onMoreClick(task, v));
            itemView.setOnClickListener(v -> listener.onTaskClick(task));
        }
    }
}

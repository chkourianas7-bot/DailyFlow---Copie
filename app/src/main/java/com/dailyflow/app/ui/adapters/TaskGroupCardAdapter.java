package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import android.util.SparseIntArray;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.utils.IconUtils;

import java.util.ArrayList;
import java.util.List;

/** Adapter for the Task Groups list: one card per group with colour dot and counts. */
public class TaskGroupCardAdapter
        extends RecyclerView.Adapter<TaskGroupCardAdapter.GroupViewHolder> {

    public interface Listener {
        void onGroupClick(TaskGroupEntity group);

        void onGroupEditClick(TaskGroupEntity group);

        void onGroupDeleteClick(TaskGroupEntity group);
    }

    private final List<TaskGroupEntity> groups = new ArrayList<>();
    private final SparseIntArray taskCounts = new SparseIntArray();
    private final Listener listener;

    public TaskGroupCardAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<TaskGroupEntity> data, SparseIntArray counts) {
        groups.clear();
        if (data != null) {
            groups.addAll(data);
        }
        taskCounts.clear();
        if (counts != null) {
            for (int i = 0; i < counts.size(); i++) {
                taskCounts.put(counts.keyAt(i), counts.valueAt(i));
            }
        }
        notifyDataSetChanged();
    }

    public TaskGroupEntity itemAt(int position) {
        if (position < 0 || position >= groups.size()) {
            return null;
        }
        return groups.get(position);
    }

    public int countFor(long groupId) {
        return taskCounts.get((int) groupId, 0);
    }

    @Override
    public int getItemCount() {
        return groups.size();
    }

    @NonNull
    @Override
    public GroupViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_task_group_card, parent, false);
        return new GroupViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull GroupViewHolder holder, int position) {
        holder.bind(groups.get(position));
    }

    public class GroupViewHolder extends RecyclerView.ViewHolder {
        private final View dot;
        private final TextView name;
        private final TextView count;
        private final ImageView chevron;

        public GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            dot = itemView.findViewById(R.id.group_dot);
            name = itemView.findViewById(R.id.group_name);
            count = itemView.findViewById(R.id.group_count);
            chevron = itemView.findViewById(R.id.group_chevron);
        }

        public void bind(TaskGroupEntity group) {
            Context context = itemView.getContext();
            int color = IconUtils.parseColor(
                    group.color, ContextCompat.getColor(context, R.color.df_primary));
            dot.setBackgroundColor(color);
            name.setText(group.name);

            int total = taskCounts.get((int) group.id, 0);
            count.setText(context.getResources().getQuantityString(
                    R.plurals.group_tasks_total, total, total));

            itemView.setOnClickListener(v -> listener.onGroupClick(group));
            itemView.setOnLongClickListener(v -> {
                listener.onGroupEditClick(group);
                return true;
            });
        }
    }
}

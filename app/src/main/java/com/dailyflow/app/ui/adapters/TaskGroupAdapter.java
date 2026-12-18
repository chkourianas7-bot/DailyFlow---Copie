package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.TaskGroup;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Sectioned task list. Group headers collapse their rows without losing scroll state.
 */
public class TaskGroupAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_TASK = 1;

    public interface Listener extends TaskAdapter.Listener {
    }

    private final List<Row> rows = new ArrayList<>();
    private final Set<Long> collapsed = new HashSet<>();
    private final Listener listener;

    public TaskGroupAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<TaskGroup> groups) {
        rows.clear();
        if (groups != null) {
            for (TaskGroup group : groups) {
                boolean expanded = !collapsed.contains(group.category.id);
                rows.add(Row.header(group, expanded));
                if (expanded) {
                    for (TaskWithCategory item : group.tasks) {
                        rows.add(Row.task(item));
                    }
                }
            }
        }
        notifyDataSetChanged();
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    /** Task at a row, or null for headers and out-of-range positions. */
    public TaskWithCategory taskAt(int position) {
        if (position < 0 || position >= rows.size()) {
            return null;
        }
        Row row = rows.get(position);
        return row.header ? null : row.item;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).header ? TYPE_HEADER : TYPE_TASK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(inflater.inflate(
                    R.layout.item_task_group_header, parent, false));
        }
        return new TaskAdapter.TaskViewHolder(inflater.inflate(
                R.layout.item_task, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (row.header) {
            ((HeaderHolder) holder).bind(row);
        } else {
            ((TaskAdapter.TaskViewHolder) holder).bind(row.item, listener, true);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    private void toggle(TaskGroup group) {
        if (!collapsed.remove(group.category.id)) {
            collapsed.add(group.category.id);
        }
        List<TaskGroup> groups = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Row row : rows) {
            if (row.header && seen.add(row.group.category.id)) {
                groups.add(row.group);
            }
        }
        submit(groups);
    }

    private static class Row {
        final boolean header;
        final TaskGroup group;
        final TaskWithCategory item;
        final boolean expanded;

        private Row(boolean header, TaskGroup group, TaskWithCategory item, boolean expanded) {
            this.header = header;
            this.group = group;
            this.item = item;
            this.expanded = expanded;
        }

        static Row header(TaskGroup group, boolean expanded) {
            return new Row(true, group, null, expanded);
        }

        static Row task(TaskWithCategory item) {
            return new Row(false, null, item, false);
        }
    }

    private class HeaderHolder extends RecyclerView.ViewHolder {
        private final View iconContainer;
        private final ImageView icon;
        private final TextView name;
        private final TextView count;
        private final ImageView chevron;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            iconContainer = itemView.findViewById(R.id.group_icon_container);
            icon = itemView.findViewById(R.id.group_icon);
            name = itemView.findViewById(R.id.group_name);
            count = itemView.findViewById(R.id.group_count);
            chevron = itemView.findViewById(R.id.group_chevron);
        }

        void bind(Row row) {
            Context context = itemView.getContext();
            name.setText(row.group.category.name.toUpperCase(Locale.ROOT));
            count.setText(context.getResources().getQuantityString(
                    R.plurals.task_count_plural,
                    row.group.tasks.size(), row.group.tasks.size()));
            UiUtils.setCategoryIcon(context, icon, iconContainer, row.group.category);
            chevron.animate().rotation(row.expanded ? 180f : 0f).setDuration(150).start();
            itemView.setContentDescription(context.getString(R.string.cd_category,
                    row.group.category.name));
            itemView.setOnClickListener(view -> toggle(row.group));
        }
    }
}

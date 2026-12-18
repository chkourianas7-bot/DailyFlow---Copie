package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.TaskSection;
import com.dailyflow.app.data.model.TaskWithCategory;

import java.util.ArrayList;
import java.util.List;

/**
 * Today list split into Overdue / Morning / Afternoon / Evening / Anytime.
 * Section headers are not swipeable, so only real task rows can be completed.
 */
public class HomeTaskAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_TASK = 1;

    private final List<Row> rows = new ArrayList<>();
    private final TaskAdapter.Listener listener;

    public HomeTaskAdapter(TaskAdapter.Listener listener) {
        this.listener = listener;
    }

    public void submit(List<TaskSection> sections) {
        rows.clear();
        if (sections != null) {
            for (TaskSection section : sections) {
                rows.add(Row.header(section));
                for (TaskWithCategory item : section.tasks) {
                    rows.add(Row.task(item));
                }
            }
        }
        notifyDataSetChanged();
    }

    public TaskWithCategory itemAt(int position) {
        if (position < 0 || position >= rows.size()) {
            return null;
        }
        Row row = rows.get(position);
        return row.header ? null : row.item;
    }

    public boolean isEmpty() {
        return rows.isEmpty();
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
                    R.layout.item_task_section_header, parent, false));
        }
        return new TaskAdapter.TaskViewHolder(inflater.inflate(
                R.layout.item_task, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (row.header) {
            ((HeaderHolder) holder).bind(row.section);
        } else {
            ((TaskAdapter.TaskViewHolder) holder).bind(row.item, listener, false);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    private static class Row {
        final boolean header;
        final TaskSection section;
        final TaskWithCategory item;

        private Row(boolean header, TaskSection section, TaskWithCategory item) {
            this.header = header;
            this.section = section;
            this.item = item;
        }

        static Row header(TaskSection section) {
            return new Row(true, section, null);
        }

        static Row task(TaskWithCategory item) {
            return new Row(false, null, item);
        }
    }

    private static class HeaderHolder extends RecyclerView.ViewHolder {
        private final TextView name;
        private final TextView count;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.section_name);
            count = itemView.findViewById(R.id.section_count);
        }

        void bind(TaskSection section) {
            Context context = itemView.getContext();
            name.setText(label(context, section.label));
            count.setText(context.getResources().getQuantityString(
                    R.plurals.task_count_plural, section.tasks.size(), section.tasks.size()));
        }

        private static int label(Context context, String key) {
            switch (key) {
                case "overdue":
                    return R.string.section_overdue;
                case "morning":
                    return R.string.section_morning;
                case "afternoon":
                    return R.string.section_afternoon;
                case "evening":
                    return R.string.section_evening;
                default:
                    return R.string.section_anytime;
            }
        }
    }
}

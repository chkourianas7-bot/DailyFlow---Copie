package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.CategoryWithCount;
import com.dailyflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class CategoryManageAdapter extends RecyclerView.Adapter<CategoryManageAdapter.Holder> {

    public interface Listener {
        void onEdit(CategoryWithCount item);

        void onDelete(CategoryWithCount item);
    }

    private final List<CategoryWithCount> items = new ArrayList<>();
    private final Listener listener;

    public CategoryManageAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<CategoryWithCount> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_category_manage, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        CategoryWithCount item = items.get(position);
        Context context = holder.itemView.getContext();
        holder.name.setText(item.category.name);
        holder.count.setText(context.getResources().getQuantityString(
                R.plurals.active_tasks_plural, item.taskCount, item.taskCount));
        UiUtils.setCategoryIcon(context, holder.icon, holder.iconContainer, item.category);
        holder.edit.setOnClickListener(view -> listener.onEdit(item));
        holder.delete.setOnClickListener(view -> listener.onDelete(item));
        holder.itemView.setOnClickListener(view -> listener.onEdit(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View iconContainer;
        final ImageView icon;
        final TextView name;
        final TextView count;
        final ImageButton edit;
        final ImageButton delete;

        Holder(@NonNull View itemView) {
            super(itemView);
            iconContainer = itemView.findViewById(R.id.manage_icon_container);
            icon = itemView.findViewById(R.id.manage_icon);
            name = itemView.findViewById(R.id.manage_name);
            count = itemView.findViewById(R.id.manage_count);
            edit = itemView.findViewById(R.id.btn_edit_category);
            delete = itemView.findViewById(R.id.btn_delete_category);
        }
    }
}

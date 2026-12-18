package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.CategoryProgress;
import com.dailyflow.app.utils.IconUtils;
import com.dailyflow.app.utils.UiUtils;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

public class CategoryCardAdapter extends RecyclerView.Adapter<CategoryCardAdapter.Holder> {

    public interface Listener {
        void onCategoryClick(CategoryProgress item);
    }

    private final List<CategoryProgress> items = new ArrayList<>();
    private final Listener listener;

    public CategoryCardAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<CategoryProgress> data) {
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
                .inflate(R.layout.item_category_card, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        CategoryProgress item = items.get(position);
        Context context = holder.itemView.getContext();
        holder.name.setText(item.category.name);
        holder.count.setText(context.getResources().getQuantityString(
                R.plurals.active_tasks_plural, item.activeTasks, item.activeTasks));
        holder.progress.setProgressCompat(item.percent, false);

        int color = IconUtils.parseColor(item.category.color,
                ContextCompat.getColor(context, R.color.df_primary));
        holder.progress.setIndicatorColor(color);
        UiUtils.setCategoryIcon(context, holder.icon, holder.iconContainer, item.category);
        holder.card.setContentDescription(context.getString(R.string.cd_category,
                item.category.name));
        holder.card.setOnClickListener(view -> listener.onCategoryClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final MaterialCardView card;
        final View iconContainer;
        final ImageView icon;
        final TextView name;
        final TextView count;
        final LinearProgressIndicator progress;

        Holder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.category_card);
            iconContainer = itemView.findViewById(R.id.category_icon_container);
            icon = itemView.findViewById(R.id.category_icon);
            name = itemView.findViewById(R.id.category_name);
            count = itemView.findViewById(R.id.category_task_count);
            progress = itemView.findViewById(R.id.category_progress);
        }
    }
}

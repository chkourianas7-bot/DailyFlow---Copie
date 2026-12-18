package com.dailyflow.app.ui.adapters;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.DayProgress;
import com.dailyflow.app.data.model.DayStatus;
import com.dailyflow.app.data.model.MonthStats;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class CalendarAdapter extends RecyclerView.Adapter<CalendarAdapter.Holder> {

    public interface Listener {
        void onDayClick(DayProgress day);
    }

    private final List<DayProgress> items = new ArrayList<>();
    private final Listener listener;

    public CalendarAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(MonthStats stats) {
        items.clear();
        if (stats == null) {
            notifyDataSetChanged();
            return;
        }
        int leading = stats.month.atDay(1).getDayOfWeek().getValue() - 1;
        for (int i = 0; i < leading; i++) {
            items.add(null);
        }
        items.addAll(stats.days);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_calendar_day, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        DayProgress day = items.get(position);
        if (day == null) {
            holder.itemView.setVisibility(View.INVISIBLE);
            holder.itemView.setClickable(false);
            return;
        }
        holder.itemView.setVisibility(View.VISIBLE);
        holder.itemView.setClickable(true);
        Context context = holder.itemView.getContext();
        holder.number.setText(String.valueOf(day.date.getDayOfMonth()));

        int textColor = ContextCompat.getColor(context, R.color.df_text_primary);
        int secondary = ContextCompat.getColor(context, R.color.df_text_secondary);
        int dotColor;

        switch (day.status) {
            case COMPLETE:
                dotColor = ContextCompat.getColor(context, R.color.df_primary);
                break;
            case PARTIAL:
                dotColor = ContextCompat.getColor(context, R.color.df_status_progress);
                break;
            case NONE:
                dotColor = ContextCompat.getColor(context, R.color.df_status_todo);
                break;
            case NEUTRAL:
            default:
                textColor = secondary;
                dotColor = ContextCompat.getColor(context, R.color.df_calendar_neutral);
                break;
        }

        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(ContextCompat.getColor(context, R.color.df_transparent));
        if (day.date.equals(LocalDate.now())) {
            background.setStroke(dp(context, 2f),
                    ContextCompat.getColor(context, R.color.df_primary));
        }
        holder.container.setBackground(background);
        holder.number.setTextColor(textColor);

        holder.dot.setVisibility(View.VISIBLE);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(dotColor);
        holder.dot.setBackground(dot);

        holder.itemView.setContentDescription(context.getString(R.string.cd_calendar_day,
                DateUtils.formatFullDate(day.date), statusText(context, day)));
        holder.itemView.setOnClickListener(view -> listener.onDayClick(day));
    }

    private static String statusText(Context context, DayProgress day) {
        if (day.total == 0) {
            return context.getString(R.string.day_summary_none);
        }
        return context.getString(R.string.day_summary_message, day.done, day.total);
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View container;
        final TextView number;
        final View dot;

        Holder(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.day_container);
            number = itemView.findViewById(R.id.day_number);
            dot = itemView.findViewById(R.id.day_dot);
        }
    }
}

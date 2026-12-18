package com.dailyflow.app.ui.progress;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.model.DayProgress;
import com.dailyflow.app.data.model.MonthStats;
import com.dailyflow.app.data.model.StatsData;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.ui.adapters.CalendarAdapter;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.StatsEngine;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.ProgressViewModel;
import com.dailyflow.app.viewmodel.ReadingViewModel;
import com.dailyflow.app.views.HeatmapView;
import com.dailyflow.app.views.TrendChartView;
import com.dailyflow.app.views.WeekdayChartView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.time.LocalDate;
import java.util.List;

public class ProgressFragment extends Fragment implements CalendarAdapter.Listener {

    private ProgressViewModel viewModel;
    private CalendarAdapter calendarAdapter;

    private TextView monthLabel;
    private TextView monthPercent;
    private TextView monthMessage;
    private TextView statCompleted;
    private TextView statInProgress;
    private TextView statTodo;
    private TextView weekLabel;
    private TextView weekText;
    private TextView monthAverage;
    private TextView bestDayValue;
    private LinearProgressIndicator monthProgress;
    private LinearProgressIndicator weekProgress;
    private TrendChartView trendChart;
    private WeekdayChartView weekdayChart;
    private HeatmapView heatmapView;
    private TextView heatmapEmpty;
    private HorizontalScrollView heatmapScroll;
    private LinearLayout categoryBreakdown;
    private LinearLayout habitRanking;
    private TextView streakCurrent;
    private TextView streakBest;
    private TextView streakPerfectDays;
    private TextView trendDelta;
    private MaterialButtonToggleGroup trendPeriodGroup;
    private StatsData latestStats;
    private int trendPeriodIndex = 1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_progress, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(ProgressViewModel.class);

        monthLabel = view.findViewById(R.id.month_label);
        monthPercent = view.findViewById(R.id.month_percent);
        monthMessage = view.findViewById(R.id.month_message);
        statCompleted = view.findViewById(R.id.stat_completed);
        statInProgress = view.findViewById(R.id.stat_in_progress);
        statTodo = view.findViewById(R.id.stat_todo);
        weekLabel = view.findViewById(R.id.week_label);
        weekText = view.findViewById(R.id.week_text);
        monthAverage = view.findViewById(R.id.month_average);
        bestDayValue = view.findViewById(R.id.best_day_value);
        monthProgress = view.findViewById(R.id.month_progress);
        weekProgress = view.findViewById(R.id.week_progress);
        trendChart = view.findViewById(R.id.trend_chart);
        weekdayChart = view.findViewById(R.id.weekday_chart);
        heatmapView = view.findViewById(R.id.heatmap_view);
        heatmapEmpty = view.findViewById(R.id.heatmap_empty);
        heatmapScroll = view.findViewById(R.id.heatmap_scroll);
        categoryBreakdown = view.findViewById(R.id.category_breakdown);
        habitRanking = view.findViewById(R.id.habit_ranking);
        streakCurrent = view.findViewById(R.id.streak_current);
        streakBest = view.findViewById(R.id.streak_best);
        streakPerfectDays = view.findViewById(R.id.streak_perfect_days);
        trendDelta = view.findViewById(R.id.trend_delta);
        trendPeriodGroup = view.findViewById(R.id.trend_period_group);
        trendPeriodGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            trendPeriodIndex = checkedId == R.id.trend_period_7
                    ? 0 : checkedId == R.id.trend_period_90 ? 2 : 1;
            renderTrend();
        });

        RecyclerView calendar = view.findViewById(R.id.calendar_recycler);
        calendarAdapter = new CalendarAdapter(this);
        calendar.setLayoutManager(new GridLayoutManager(requireContext(), 7));
        calendar.setAdapter(calendarAdapter);

        view.findViewById(R.id.btn_prev_month).setOnClickListener(view1 ->
                viewModel.previousMonth());
        view.findViewById(R.id.btn_next_month).setOnClickListener(view1 ->
                viewModel.nextMonth());
        view.findViewById(R.id.btn_progress_today).setOnClickListener(view1 ->
                viewModel.goToToday());

        viewModel.getStats().observe(getViewLifecycleOwner(), this::bind);
        viewModel.getOverall().observe(getViewLifecycleOwner(), this::bindOverall);

        view.findViewById(R.id.progress_reading_card).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openReading());
        new ViewModelProvider(this).get(ReadingViewModel.class)
                .getReadingData().observe(getViewLifecycleOwner(), reading -> {
                    if (reading == null || getView() == null) {
                        return;
                    }
                    ((TextView) requireView().findViewById(R.id.progress_reading_today))
                            .setText(String.valueOf(reading.summary.todayPages));
                    ((TextView) requireView().findViewById(R.id.progress_reading_streak))
                            .setText(getString(R.string.reading_streak,
                                    reading.summary.currentStreak));
                    ((TextView) requireView().findViewById(R.id.progress_reading_summary))
                            .setText(getString(R.string.reading_log_format,
                                    reading.summary.totalPages,
                                    reading.summary.totalMinutes));
                });
    }

    private void bindOverall(StatsData stats) {
        if (stats == null || getView() == null) {
            return;
        }
        latestStats = stats;
        streakCurrent.setText(requireContext().getResources().getQuantityString(
                R.plurals.streak_days, stats.currentStreak, stats.currentStreak));
        streakBest.setText(requireContext().getResources().getQuantityString(
                R.plurals.streak_days, stats.bestStreak, stats.bestStreak));
        streakPerfectDays.setText(String.valueOf(stats.activeDays));

        weekdayChart.setData(stats.weekdayPercent, StatsEngine.weekdayLabels());
        weekdayChart.setContentDescription(getString(R.string.weekday_accessibility));
        heatmapView.setOnDayClickListener(this::showDayDetail);
        heatmapView.setData(stats.heatmapPercent,
                DateUtils.startOfWeek(LocalDate.now())
                        .minusWeeks(StatsEngine.HEATMAP_WEEKS - 1));
        heatmapView.setContentDescription(getString(R.string.heatmap_accessibility));
        heatmapEmpty.setVisibility(heatmapView.hasRecordedDays()
                ? View.GONE : View.VISIBLE);
        heatmapScroll.post(() -> heatmapScroll.fullScroll(View.FOCUS_RIGHT));

        renderTrend();
        bindHabits(stats);

        categoryBreakdown.removeAllViews();
        if (stats.categories.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.no_category_stats);
            empty.setTextSize(12f);
            empty.setAlpha(0.7f);
            categoryBreakdown.addView(empty);
            return;
        }
        for (StatsData.CategoryStat category : stats.categories) {
            categoryBreakdown.addView(categoryRow(category));
        }
    }

    private void renderTrend() {
        if (latestStats == null || trendDelta == null || getView() == null) {
            return;
        }
        int[] windows = {7, 30, 90};
        int days = windows[trendPeriodIndex];
        List<DayProgress> recent = latestStats.recentDays;
        int from = Math.max(0, recent.size() - days);
        trendChart.setData(recent.subList(from, recent.size()));
        trendChart.setContentDescription(getString(R.string.trend));
        int delta = latestStats.trendDelta[trendPeriodIndex];
        if (latestStats.trendCurrent[trendPeriodIndex] == 0
                && latestStats.trendPrevious[trendPeriodIndex] == 0) {
            trendDelta.setText(R.string.trend_empty);
        } else if (delta > 0) {
            trendDelta.setText(getString(R.string.trend_delta_up, delta));
        } else if (delta < 0) {
            trendDelta.setText(getString(R.string.trend_delta_down, delta));
        } else {
            trendDelta.setText(R.string.trend_delta_flat);
        }
    }

    private void bindHabits(StatsData stats) {
        habitRanking.removeAllViews();
        if (stats.habits.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.no_habit_stats);
            empty.setTextSize(12f);
            empty.setAlpha(0.7f);
            habitRanking.addView(empty);
            return;
        }
        for (StatsData.HabitStat habit : stats.habits) {
            habitRanking.addView(habitRow(habit));
        }
    }

    private View habitRow(StatsData.HabitStat habit) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(6 * getResources().getDisplayMetrics().density);
        row.setPadding(0, padding, 0, padding);

        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(requireContext());
        name.setText(habit.title);
        name.setTextSize(14f);
        header.addView(name, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView streak = new TextView(requireContext());
        streak.setText(getString(R.string.habit_streak_format, habit.currentStreak));
        streak.setTextSize(11f);
        streak.setAlpha(0.7f);
        header.addView(streak);

        TextView value = new TextView(requireContext());
        value.setText(getString(R.string.percent_format, habit.percent));
        value.setTextSize(12f);
        value.setAlpha(0.75f);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        valueParams.setMarginStart(Math.round(10 * getResources().getDisplayMetrics().density));
        header.addView(value, valueParams);

        LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
        bar.setMax(100);
        bar.setProgressCompat(habit.percent, false);
        try {
            bar.setIndicatorColor(Color.parseColor(habit.color));
        } catch (IllegalArgumentException ignored) {
        }
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(6 * getResources().getDisplayMetrics().density));
        barParams.topMargin = Math.round(6 * getResources().getDisplayMetrics().density);

        row.addView(header);
        row.addView(bar, barParams);
        row.setContentDescription(getString(R.string.habit_row_description,
                habit.title, habit.percent,
                getString(R.string.habit_streak_format, habit.currentStreak)));
        return row;
    }

    private View categoryRow(StatsData.CategoryStat category) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(6 * getResources().getDisplayMetrics().density);
        row.setPadding(0, padding, 0, padding);

        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(requireContext());
        name.setText(category.name);
        name.setTextSize(14f);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(name, nameParams);

        TextView value = new TextView(requireContext());
        value.setText(requireContext().getString(R.string.percent_format, category.percent));
        value.setTextSize(12f);
        value.setAlpha(0.75f);
        header.addView(value);

        LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
        bar.setMax(100);
        bar.setProgressCompat(category.percent, false);
        try {
            bar.setIndicatorColor(Color.parseColor(category.color));
        } catch (IllegalArgumentException ignored) {
            // Keep the default indicator colour if the stored hex is malformed.
        }
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(6 * getResources().getDisplayMetrics().density));
        barParams.topMargin = Math.round(6 * getResources().getDisplayMetrics().density);

        row.addView(header);
        row.addView(bar, barParams);
        row.setContentDescription(requireContext().getString(R.string.category_row_description,
                category.name, category.percent));
        return row;
    }

    private void bind(MonthStats stats) {
        if (stats == null || getView() == null) {
            return;
        }
        monthLabel.setText(DateUtils.formatMonthYear(stats.month));
        monthPercent.setText(requireContext().getString(R.string.percent_format, stats.percent));
        UiUtils.setProgress(monthProgress, stats.percent);
        monthMessage.setText(messageFor(stats));

        statCompleted.setText(String.valueOf(stats.done));
        statInProgress.setText(String.valueOf(stats.inProgress));
        statTodo.setText(String.valueOf(stats.todo));

        weekLabel.setText(stats.currentWeek
                ? requireContext().getString(R.string.this_week)
                : requireContext().getString(R.string.week_of,
                DateUtils.formatMonthDay(stats.weekStart)));
        UiUtils.setProgress(weekProgress, stats.weeklyPercent);
        weekText.setText(requireContext().getString(R.string.weekly_completed,
                stats.weeklyDone, stats.weeklyTotal));

        int average = averagePercent(stats);
        monthAverage.setText(requireContext().getString(R.string.percent_format, average));
        if (stats.bestDay == null) {
            bestDayValue.setText(R.string.no_data);
        } else {
            bestDayValue.setText(requireContext().getString(R.string.best_day_detail,
                    DateUtils.formatMonthDay(stats.bestDay.date),
                    requireContext().getString(R.string.percent_format,
                            stats.bestDay.percent)));
        }

        calendarAdapter.submit(stats);
    }

    private int averagePercent(MonthStats stats) {
        int days = 0;
        int sum = 0;
        for (DayProgress day : stats.days) {
            if (day.total > 0) {
                days++;
                sum += day.percent;
            }
        }
        return days == 0 ? 0 : Math.round(sum / (float) days);
    }

    private String messageFor(MonthStats stats) {
        if (stats.total == 0) {
            return requireContext().getString(R.string.month_progress_empty);
        }
        if (stats.percent >= 70) {
            return requireContext().getString(R.string.month_progress_high);
        }
        if (stats.percent >= 35) {
            return requireContext().getString(R.string.month_progress_mid);
        }
        return requireContext().getString(R.string.month_progress_low);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refresh();
        }
    }

    @Override
    public void onDayClick(DayProgress day) {
        showDayDetail(day.date);
    }

    private void showDayDetail(LocalDate date) {
        List<TaskWithCategory> tasks = viewModel.tasksForDate(date);
        if (tasks.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(DateUtils.formatFullDate(date))
                    .setMessage(R.string.day_summary_none)
                    .setPositiveButton(R.string.close, null)
                    .show();
            return;
        }
        StringBuilder message = new StringBuilder();
        for (TaskWithCategory item : tasks) {
            if (message.length() > 0) {
                message.append('\n');
            }
            message.append(statusMark(item.status)).append(' ').append(item.task.title);
            message.append(" — ").append(statusLabel(item.status));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(DateUtils.formatFullDate(date))
                .setMessage(message)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private String statusMark(String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return "✓";
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return "◐";
        }
        if (TaskEntity.STATUS_SKIPPED.equals(status)) {
            return "–";
        }
        return "○";
    }

    private String statusLabel(String status) {
        if (TaskEntity.STATUS_DONE.equals(status)) {
            return getString(R.string.completed);
        }
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            return getString(R.string.in_progress);
        }
        if (TaskEntity.STATUS_SKIPPED.equals(status)) {
            return getString(R.string.status_skipped);
        }
        return getString(R.string.to_do);
    }
}

package com.dailyflow.app.ui.reading;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.model.BookProgress;
import com.dailyflow.app.data.model.ReadingData;
import com.dailyflow.app.data.model.ReadingDayStat;
import com.dailyflow.app.data.model.ReadingGoalProgress;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.ui.adapters.BookAdapter;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ReadingUi;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.ReadingViewModel;
import com.dailyflow.app.views.HeatmapView;
import com.dailyflow.app.views.ReadingBarChartView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public class ReadingActivity extends AppCompatActivity implements BookAdapter.Listener {

    private ReadingViewModel viewModel;
    private BookAdapter bookAdapter;

    private View libraryScroll;
    private View insightsScroll;
    private View goalsScroll;
    private View fab;
    private View currentCard;
    private View emptyState;
    private RecyclerView booksRecycler;
    private HeatmapView heatmap;
    private HorizontalScrollView heatmapScroll;
    private ReadingBarChartView barChart;
    private boolean heatmapScrolled;
    private boolean goalsBound;

    private EditText dailyPages;
    private EditText dailyMinutes;
    private EditText weeklyPages;
    private EditText weeklyMinutes;
    private EditText monthlyPages;
    private EditText monthlyMinutes;
    private ReadingData data;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reading);
        ThemeManager.applySystemBars(this);

        viewModel = new ViewModelProvider(this).get(ReadingViewModel.class);
        bindViews();
        setupTabs();
        setupBooks();
        setupGoals();
        setupHeatmap();

        MaterialToolbar toolbar = findViewById(R.id.reading_toolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        toolbar.inflateMenu(R.menu.menu_reading);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_add_book) {
                openBookEditor(0L);
                return true;
            }
            return false;
        });

        viewModel.getReadingData().observe(this, this::bind);
    }

    @Override
    protected void onResume() {
        super.onResume();
        viewModel.refresh();
    }

    private void bindViews() {
        libraryScroll = findViewById(R.id.reading_library_scroll);
        insightsScroll = findViewById(R.id.reading_insights_scroll);
        goalsScroll = findViewById(R.id.reading_goals_scroll);
        fab = findViewById(R.id.reading_fab_add);
        currentCard = findViewById(R.id.reading_current_card);
        emptyState = findViewById(R.id.reading_empty);
        booksRecycler = findViewById(R.id.reading_books_recycler);
        heatmap = findViewById(R.id.reading_heatmap);
        heatmapScroll = (HorizontalScrollView) heatmap.getParent();
        barChart = findViewById(R.id.reading_bar_chart);

        dailyPages = findViewById(R.id.goal_daily_pages);
        dailyMinutes = findViewById(R.id.goal_daily_minutes);
        weeklyPages = findViewById(R.id.goal_weekly_pages);
        weeklyMinutes = findViewById(R.id.goal_weekly_minutes);
        monthlyPages = findViewById(R.id.goal_monthly_pages);
        monthlyMinutes = findViewById(R.id.goal_monthly_minutes);

        fab.setOnClickListener(view -> openBookEditor(0L));
        findViewById(R.id.reading_empty_add).setOnClickListener(view -> openBookEditor(0L));
        currentCard.setOnClickListener(view -> {
            if (data != null && data.currentBook != null) {
                openBook(data.currentBook.id);
            }
        });
    }

    private void setupTabs() {
        MaterialButtonToggleGroup group = findViewById(R.id.reading_tab_group);
        group.addOnButtonCheckedListener((buttonGroup, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            boolean library = checkedId == R.id.reading_tab_library_button;
            libraryScroll.setVisibility(library ? View.VISIBLE : View.GONE);
            insightsScroll.setVisibility(checkedId == R.id.reading_tab_insights_button
                    ? View.VISIBLE : View.GONE);
            goalsScroll.setVisibility(checkedId == R.id.reading_tab_goals_button
                    ? View.VISIBLE : View.GONE);
            fab.setVisibility(library ? View.VISIBLE : View.GONE);
            if (checkedId == R.id.reading_tab_insights_button) {
                scrollHeatmapToEnd();
            }
        });
    }

    private void setupBooks() {
        bookAdapter = new BookAdapter(this);
        booksRecycler.setLayoutManager(new LinearLayoutManager(this));
        booksRecycler.setAdapter(bookAdapter);
        booksRecycler.setNestedScrollingEnabled(false);
    }

    private void setupHeatmap() {
        heatmap.setOnDayClickListener(this::showDay);
        heatmap.addOnLayoutChangeListener((view, left, top, right, bottom,
                                           oldLeft, oldTop, oldRight, oldBottom) -> {
            if (!heatmapScrolled && heatmap.getWidth() > 0) {
                heatmapScrolled = true;
                heatmapScroll.scrollTo(heatmap.getWidth(), 0);
            }
        });
    }

    private void setupGoals() {
        findViewById(R.id.goal_daily_save).setOnClickListener(view -> saveGoal(
                com.dailyflow.app.data.entity.ReadingGoalEntity.PERIOD_DAILY,
                dailyPages, dailyMinutes));
        findViewById(R.id.goal_weekly_save).setOnClickListener(view -> saveGoal(
                com.dailyflow.app.data.entity.ReadingGoalEntity.PERIOD_WEEKLY,
                weeklyPages, weeklyMinutes));
        findViewById(R.id.goal_monthly_save).setOnClickListener(view -> saveGoal(
                com.dailyflow.app.data.entity.ReadingGoalEntity.PERIOD_MONTHLY,
                monthlyPages, monthlyMinutes));
    }

    private void saveGoal(String period, EditText pagesInput, EditText minutesInput) {
        int pages = parseNumber(pagesInput);
        int minutes = parseNumber(minutesInput);
        viewModel.saveGoal(period, pages, minutes, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                goalsBound = false;
                Toast.makeText(ReadingActivity.this, R.string.reading_goal_saved,
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(ReadingActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bind(ReadingData reading) {
        data = reading;
        bookAdapter.submit(reading.bookProgress);
        emptyState.setVisibility(reading.books.isEmpty() ? View.VISIBLE : View.GONE);
        booksRecycler.setVisibility(reading.books.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.reading_book_count).setVisibility(
                reading.books.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.reading_book_count)).setText(
                getString(R.string.reading_book_count, reading.books.size()));

        TextView pages = findViewById(R.id.reading_dashboard_pages);
        pages.setText(String.valueOf(reading.summary.todayPages));
        TextView streak = findViewById(R.id.reading_dashboard_streak);
        streak.setText(String.valueOf(reading.summary.currentStreak));
        TextView completed = findViewById(R.id.reading_dashboard_completed);
        completed.setText(String.valueOf(reading.summary.booksCompleted));

        bindCurrentBook(reading);
        bindGoalStrip(reading);
        bindInsights(reading);
        bindGoalSummary(reading);
        if (!goalsBound) {
            goalsBound = true;
            bindGoalInputs(reading);
        }

        heatmap.setData(reading.heatmapPercent, reading.heatmapStart);
        findViewById(R.id.reading_heatmap_empty).setVisibility(
                heatmap.hasRecordedDays() ? View.GONE : View.VISIBLE);
        scrollHeatmapToEnd();
    }

    private void bindCurrentBook(ReadingData reading) {
        if (reading.currentBook == null
                || !com.dailyflow.app.data.entity.ReadingBookEntity.STATUS_READING
                .equals(reading.currentBook.status)) {
            currentCard.setVisibility(View.GONE);
            return;
        }
        BookProgress progress = null;
        for (BookProgress item : reading.bookProgress) {
            if (item.book.id == reading.currentBook.id) {
                progress = item;
                break;
            }
        }
        currentCard.setVisibility(View.VISIBLE);
        TextView title = findViewById(R.id.current_book_title);
        title.setText(reading.currentBook.title);
        TextView percent = findViewById(R.id.current_book_percent);
        percent.setText(getString(R.string.reading_percent,
                progress == null ? 0 : progress.percent));
        LinearProgressIndicator bar = findViewById(R.id.current_book_progress);
        UiUtils.setProgress(bar, progress == null ? 0 : progress.percent);
        ReadingUi.bindCover(this, findViewById(R.id.current_book_cover),
                findViewById(R.id.current_book_initial), reading.currentBook);
    }

    private void bindGoalStrip(ReadingData reading) {
        String period;
        ReadingGoalProgress progress;
        int labelRes;
        if (reading.dailyGoal.hasAnyTarget()) {
            period = getString(R.string.reading_goal_daily);
            progress = reading.dailyGoal;
        } else if (reading.weeklyGoal.hasAnyTarget()) {
            period = getString(R.string.reading_goal_weekly);
            progress = reading.weeklyGoal;
        } else if (reading.monthlyGoal.hasAnyTarget()) {
            period = getString(R.string.reading_goal_monthly);
            progress = reading.monthlyGoal;
        } else {
            progress = null;
            period = null;
        }
        TextView strip = findViewById(R.id.reading_goal_strip_text);
        if (progress == null) {
            strip.setText(R.string.reading_goal_not_set);
            return;
        }
        strip.setText(getString(R.string.reading_goal_strip, period, goalText(progress)));
    }

    private void bindInsights(ReadingData reading) {
        ((TextView) findViewById(R.id.insight_today)).setText(
                logText(reading.summary.todayPages, reading.summary.todayMinutes));
        ((TextView) findViewById(R.id.insight_week)).setText(
                logText(reading.summary.weekPages, reading.summary.weekMinutes));
        ((TextView) findViewById(R.id.insight_month)).setText(
                logText(reading.summary.monthPages, reading.summary.monthMinutes));
        ((TextView) findViewById(R.id.insight_year)).setText(
                logText(reading.summary.yearPages, reading.summary.yearMinutes));

        ((TextView) findViewById(R.id.stat_pages_value)).setText(
                String.valueOf(reading.summary.totalPages));
        ((TextView) findViewById(R.id.stat_time_value)).setText(
                reading.summary.totalMinutes == 0
                        ? getString(R.string.reading_minutes_format, 0)
                        : ReadingUi.duration(this, reading.summary.totalMinutes));
        ((TextView) findViewById(R.id.stat_sessions_value)).setText(
                String.valueOf(reading.summary.totalSessions));
        ((TextView) findViewById(R.id.stat_speed_value)).setText(
                String.valueOf(reading.summary.pagesPerHour));
        ((TextView) findViewById(R.id.stat_avg_pages_value)).setText(
                String.valueOf(reading.summary.avgPagesPerSession));
        ((TextView) findViewById(R.id.stat_avg_minutes_value)).setText(
                getString(R.string.reading_minutes_format,
                        reading.summary.avgMinutesPerSession));
        ((TextView) findViewById(R.id.stat_consistency_value)).setText(
                getString(R.string.reading_percent, reading.summary.consistencyPercent));
        ((TextView) findViewById(R.id.stat_best_streak_value)).setText(
                getString(R.string.reading_days_format, reading.summary.bestStreak));

        barChart.setDays(reading.last30Days);
        barChart.setContentDescription(buildChartDescription(reading.last30Days));
    }

    private void bindGoalSummary(ReadingData reading) {
        bindSummaryRow(R.id.goal_summary_daily_value,
                R.id.goal_summary_daily_progress, reading.dailyGoal);
        bindSummaryRow(R.id.goal_summary_weekly_value,
                R.id.goal_summary_weekly_progress, reading.weeklyGoal);
        bindSummaryRow(R.id.goal_summary_monthly_value,
                R.id.goal_summary_monthly_progress, reading.monthlyGoal);
    }

    private void bindSummaryRow(int textId, int barId, ReadingGoalProgress progress) {
        TextView text = findViewById(textId);
        LinearProgressIndicator bar = findViewById(barId);
        if (progress == null || !progress.hasAnyTarget()) {
            text.setText(R.string.reading_goal_not_set);
            UiUtils.setProgress(bar, 0);
            return;
        }
        text.setText(goalText(progress));
        UiUtils.setProgress(bar, goalPercent(progress));
    }

    private void bindGoalInputs(ReadingData reading) {
        dailyPages.setText(reading.dailyGoal.targetPages == 0
                ? "" : String.valueOf(reading.dailyGoal.targetPages));
        dailyMinutes.setText(reading.dailyGoal.targetMinutes == 0
                ? "" : String.valueOf(reading.dailyGoal.targetMinutes));
        weeklyPages.setText(reading.weeklyGoal.targetPages == 0
                ? "" : String.valueOf(reading.weeklyGoal.targetPages));
        weeklyMinutes.setText(reading.weeklyGoal.targetMinutes == 0
                ? "" : String.valueOf(reading.weeklyGoal.targetMinutes));
        monthlyPages.setText(reading.monthlyGoal.targetPages == 0
                ? "" : String.valueOf(reading.monthlyGoal.targetPages));
        monthlyMinutes.setText(reading.monthlyGoal.targetMinutes == 0
                ? "" : String.valueOf(reading.monthlyGoal.targetMinutes));

        bindGoalText(R.id.goal_daily_progress, R.id.goal_daily_progress_bar,
                reading.dailyGoal);
        bindGoalText(R.id.goal_weekly_progress, R.id.goal_weekly_progress_bar,
                reading.weeklyGoal);
        bindGoalText(R.id.goal_monthly_progress, R.id.goal_monthly_progress_bar,
                reading.monthlyGoal);
    }

    private void bindGoalText(int textId, int barId, ReadingGoalProgress progress) {
        TextView text = findViewById(textId);
        LinearProgressIndicator bar = findViewById(barId);
        if (progress == null || !progress.hasAnyTarget()) {
            text.setText(R.string.reading_goal_not_set);
            UiUtils.setProgress(bar, 0);
            return;
        }
        text.setText(goalText(progress));
        UiUtils.setProgress(bar, goalPercent(progress));
    }

    private String goalText(ReadingGoalProgress progress) {
        StringBuilder text = new StringBuilder();
        if (progress.hasPageTarget()) {
            text.append(getString(R.string.reading_goal_progress,
                    progress.actualPages, progress.targetPages));
        }
        if (progress.hasMinuteTarget()) {
            if (text.length() > 0) {
                text.append(" · ");
            }
            text.append(getString(R.string.reading_goal_progress_minutes,
                    progress.actualMinutes, progress.targetMinutes));
        }
        return text.toString();
    }

    private int goalPercent(ReadingGoalProgress progress) {
        if (progress.hasPageTarget() && progress.hasMinuteTarget()) {
            return Math.min(progress.pagePercent(), progress.minutePercent());
        }
        return progress.hasPageTarget() ? progress.pagePercent() : progress.minutePercent();
    }

    private String logText(int pages, int minutes) {
        return getString(R.string.reading_log_format, pages, minutes);
    }

    private String buildChartDescription(List<ReadingDayStat> days) {
        int pages = 0;
        for (ReadingDayStat day : days) {
            pages += day.pages;
        }
        return getString(R.string.reading_chart_description, pages);
    }

    private void scrollHeatmapToEnd() {
        heatmapScroll.post(() -> {
            if (!heatmapScrolled && heatmap.getWidth() > 0) {
                heatmapScrolled = true;
                heatmapScroll.scrollTo(heatmap.getWidth(), 0);
            }
        });
    }

    private void showDay(LocalDate date) {
        if (data == null) {
            return;
        }
        int pages = 0;
        int minutes = 0;
        int sessions = 0;
        String iso = DateUtils.toIso(date);
        for (ReadingSessionEntity session : data.sessions) {
            if (iso.equals(session.date)) {
                pages += session.pagesRead;
                minutes += session.durationMinutes;
                sessions++;
            }
        }
        String message = getString(R.string.reading_log_format, pages, minutes)
                + "\n" + getString(R.string.reading_sessions_count, sessions);
        new MaterialAlertDialogBuilder(this)
                .setTitle(DateUtils.formatMediumDate(date))
                .setMessage(message)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    @Override
    public void onBookClick(BookProgress item) {
        openBook(item.book.id);
    }

    private void openBook(long bookId) {
        Intent intent = new Intent(this, BookDetailActivity.class);
        intent.putExtra(BookDetailActivity.EXTRA_BOOK_ID, bookId);
        startActivity(intent);
    }

    private void openBookEditor(long bookId) {
        Intent intent = new Intent(this, BookEditorActivity.class);
        if (bookId > 0) {
            intent.putExtra(BookEditorActivity.EXTRA_BOOK_ID, bookId);
        }
        startActivity(intent);
    }

    private static int parseNumber(EditText input) {
        String value = input.getText() == null ? "" : input.getText().toString().trim();
        if (value.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(value));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}

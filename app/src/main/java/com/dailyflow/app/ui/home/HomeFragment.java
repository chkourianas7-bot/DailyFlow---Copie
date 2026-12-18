package com.dailyflow.app.ui.home;

import android.os.Bundle;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Chronometer;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.model.ActiveTimer;
import com.dailyflow.app.data.model.CategoryProgress;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.OverdueReviewCandidate;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.ui.adapters.CategoryCardAdapter;
import com.dailyflow.app.ui.adapters.HomeTaskAdapter;
import com.dailyflow.app.ui.adapters.TaskAdapter;
import com.dailyflow.app.ui.common.SwipeToComplete;
import com.dailyflow.app.ui.common.TaskActions;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.ui.tasks.OverdueReviewBottomSheet;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.HomeViewModel;
import com.dailyflow.app.viewmodel.ReadingViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HomeFragment extends Fragment implements TaskAdapter.Listener {

    private HomeViewModel viewModel;
    private HomeTaskAdapter taskAdapter;
    private CategoryCardAdapter categoryAdapter;
    private List<CategoryEntity> categories = Collections.emptyList();

    private TextView greeting;
    private TextView motivation;
    private TextView dateLabel;
    private TextView percentLabel;
    private TextView doneCount;
    private TextView progressCount;
    private TextView todoCount;
    private TextView taskCount;
    private TextView nextUpTitle;
    private TextView nextUpTime;
    private View nextUpCard;
    private View activeTaskCard;
    private ActiveTimer activeTimer;
    private ActiveTimerHolder activeTimerHolder;
    private LinearProgressIndicator progressBar;
    private RecyclerView tasksRecycler;
    private RecyclerView categoriesRecycler;
    private LinearLayout emptyState;
    private EditText quickAddInput;
    private boolean overduePromptShown;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);

        greeting = view.findViewById(R.id.greeting);
        motivation = view.findViewById(R.id.motivation);
        dateLabel = view.findViewById(R.id.date_label);
        percentLabel = view.findViewById(R.id.home_progress_percent);
        doneCount = view.findViewById(R.id.home_done_count);
        progressCount = view.findViewById(R.id.home_progress_count);
        todoCount = view.findViewById(R.id.home_todo_count);
        taskCount = view.findViewById(R.id.home_task_count);
        nextUpCard = view.findViewById(R.id.next_up_card);
        nextUpTitle = view.findViewById(R.id.next_up_title);
        nextUpTime = view.findViewById(R.id.next_up_time);
        activeTaskCard = view.findViewById(R.id.active_task_card);
        activeTimerHolder = new ActiveTimerHolder(activeTaskCard);
        activeTaskCard.findViewById(R.id.active_task_pause).setOnClickListener(view1 ->
                viewModel.pauseActiveTask());
        activeTaskCard.findViewById(R.id.active_task_complete).setOnClickListener(view1 ->
                viewModel.completeActiveTask());
        activeTaskCard.setOnClickListener(view1 -> {
            ActiveTimer timer = activeTimer;
            if (timer != null) {
                ((MainActivity) requireActivity()).openTaskEditor(timer.taskId,
                        DateUtils.parseDateOr(timer.occurrenceDate, LocalDate.now()));
            }
        });
        progressBar = view.findViewById(R.id.home_progress_bar);
        tasksRecycler = view.findViewById(R.id.tasks_recycler);
        categoriesRecycler = view.findViewById(R.id.categories_recycler);
        emptyState = view.findViewById(R.id.home_empty);

        greeting.setText(buildGreeting());
        dateLabel.setText(DateUtils.formatFullDate(LocalDate.now()));
        motivation.setText(R.string.motivation);

        categoryAdapter = new CategoryCardAdapter(item ->
                ((MainActivity) requireActivity()).openCategories());
        categoriesRecycler.setLayoutManager(new LinearLayoutManager(requireContext(),
                RecyclerView.HORIZONTAL, false));
        categoriesRecycler.setAdapter(categoryAdapter);

        taskAdapter = new HomeTaskAdapter(this);
        tasksRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        tasksRecycler.setAdapter(taskAdapter);
        tasksRecycler.setNestedScrollingEnabled(false);
        new ItemTouchHelper(new SwipeToComplete(requireContext(),
                taskAdapter::itemAt, viewModel::completeWithUndo,
                viewModel::moveToTomorrowWithUndo))
                .attachToRecyclerView(tasksRecycler);

        quickAddInput = view.findViewById(R.id.quick_add_input);
        quickAddInput.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitQuickAdd();
                return true;
            }
            return false;
        });
        view.findViewById(R.id.quick_add_send).setOnClickListener(view1 ->
                submitQuickAdd());
        view.findViewById(R.id.quick_add_more).setOnClickListener(view1 ->
                showQuickAddSheet());

        view.findViewById(R.id.btn_daily_notes).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openNotes());
        view.findViewById(R.id.btn_notifications).setOnClickListener(view1 ->
                showReminders());
        view.findViewById(R.id.btn_see_categories).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openCategories());
        view.findViewById(R.id.btn_empty_add_task).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openTaskEditor(0L));
        view.findViewById(R.id.progress_card).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).showProgressTab());
        view.findViewById(R.id.home_reading_card).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openReading());

        new ViewModelProvider(this).get(ReadingViewModel.class)
                .getReadingData().observe(getViewLifecycleOwner(), reading -> {
                    if (reading == null || getView() == null) {
                        return;
                    }
                    ((TextView) requireView().findViewById(R.id.home_reading_pages))
                            .setText(String.valueOf(reading.summary.todayPages));
                    ((TextView) requireView().findViewById(R.id.home_reading_streak))
                            .setText(getString(R.string.reading_streak,
                                    reading.summary.currentStreak));
                    TextView title = requireView().findViewById(R.id.home_reading_title);
                    if (reading.currentBook != null) {
                        title.setText(reading.currentBook.title);
                    } else if (reading.books.isEmpty()) {
                        title.setText(R.string.reading_no_books_title);
                    } else {
                        title.setText(R.string.reading_subtitle);
                    }
                });

        viewModel.getCategories().observe(getViewLifecycleOwner(), list -> {
            categories = list == null ? Collections.emptyList() : list;
        });
        viewModel.getHomeData().observe(getViewLifecycleOwner(), this::bind);
        viewModel.getActiveTimer().observe(getViewLifecycleOwner(), timer -> {
            activeTimer = timer;
            activeTimerHolder.bind(timer);
        });
        viewModel.getConflict().observe(getViewLifecycleOwner(), this::showConflictDialog);
        viewModel.getOverdueCandidate().observe(getViewLifecycleOwner(), candidate -> {
            if (candidate == null || overduePromptShown || getView() == null) {
                return;
            }
            if (getParentFragmentManager().findFragmentByTag("overdue_review") != null) {
                return;
            }
            overduePromptShown = true;
            showOverdueReview(candidate);
        });
        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                UiUtils.showMessage(requireView(), message);
                viewModel.clearMessage();
            }
        });
        viewModel.getUndoAction().observe(getViewLifecycleOwner(), action -> {
            if (action == null || getView() == null) {
                return;
            }
            com.google.android.material.snackbar.Snackbar.make(requireView(), action.message,
                            com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                    .setAction(R.string.undo, view1 -> action.undo.run())
                    .show();
            viewModel.clearUndoAction();
        });
    }

    private void bind(HomeData data) {
        if (data == null || getView() == null) {
            return;
        }
        percentLabel.setText(requireContext().getString(R.string.percent_format, data.percent));
        UiUtils.setProgress(progressBar, data.percent);
        doneCount.setText(String.valueOf(data.done));
        progressCount.setText(String.valueOf(data.inProgress));
        todoCount.setText(String.valueOf(data.todo));

        taskCount.setText(requireContext().getResources().getQuantityString(
                R.plurals.task_count_plural, data.tasks.size(), data.tasks.size()));
        taskAdapter.submit(data.sections);
        boolean empty = data.tasks.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        tasksRecycler.setVisibility(empty ? View.GONE : View.VISIBLE);

        bindNextUp(data.nextUp);
        com.dailyflow.app.widget.TodayWidgetProvider.refresh(requireContext());

        List<CategoryProgress> visibleCategories = new ArrayList<>();
        for (CategoryProgress category : data.categories) {
            if (category.activeTasks > 0) {
                visibleCategories.add(category);
            }
        }
        categoryAdapter.submit(visibleCategories);
        categoriesRecycler.setVisibility(visibleCategories.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void bindNextUp(TaskWithCategory nextUp) {
        if (nextUp == null) {
            nextUpCard.setVisibility(View.GONE);
            return;
        }
        nextUpCard.setVisibility(View.VISIBLE);
        nextUpTitle.setText(nextUp.task.title);
        String time = nextUp.task.reminderTime == null || nextUp.task.reminderTime.isEmpty()
                ? getString(R.string.any_time)
                : DateUtils.formatTime(nextUp.task.reminderTime);
        if (nextUp.overdue) {
            time = getString(R.string.overdue_on,
                    DateUtils.formatMonthDay(nextUp.displayDate));
        }
        nextUpTime.setText(time);
        nextUpCard.setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openTaskEditor(nextUp.task.id, nextUp.displayDate));
        nextUpCard.setOnLongClickListener(view1 -> {
            TaskActions.confirmDelete(requireActivity(), nextUp, actionListener());
            return true;
        });
        requireView().findViewById(R.id.next_up_done).setOnClickListener(view1 ->
                viewModel.completeWithUndo(nextUp));
    }

    private void showConflictDialog(LifecycleResult conflict) {
        if (conflict == null || getContext() == null) {
            return;
        }
        String running = conflict.activeTaskTitle == null
                || conflict.activeTaskTitle.trim().isEmpty()
                ? getString(R.string.timer_conflict_unknown_task)
                : conflict.activeTaskTitle;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.timer_conflict_title)
                .setMessage(getString(R.string.timer_conflict_message, running))
                .setPositiveButton(R.string.timer_conflict_confirm,
                        (dialog, which) -> viewModel.switchToConflictingTask())
                .setNegativeButton(R.string.close,
                        (dialog, which) -> viewModel.clearConflict())
                .setOnCancelListener(dialog -> viewModel.clearConflict())
                .show();
    }

    private void showOverdueReview(OverdueReviewCandidate candidate) {
        OverdueReviewBottomSheet sheet = OverdueReviewBottomSheet.newInstance(candidate);
        sheet.setListener(new OverdueReviewBottomSheet.Listener() {
            @Override
            public void onReview(String action, LocalDate rescheduleTo, String priority,
                                 String reasonCode, String explanation) {
                viewModel.reviewOverdue(candidate.taskId, candidate.occurrenceDate,
                        reasonCode, explanation, action, rescheduleTo, priority);
                if (TaskOverdueReviewEntity.ACTION_BREAK_DOWN.equals(action)
                        && isAdded()) {
                    ((MainActivity) requireActivity()).openTaskEditor(
                            candidate.taskId, candidate.occurrenceDate);
                }
            }

            @Override
            public void onDismissed(String reasonCode, String explanation) {
                // A dismissal is still a decision: keep the occurrence and never prompt
                // this same occurrence again.
                viewModel.reviewOverdue(candidate.taskId, candidate.occurrenceDate,
                        reasonCode == null || reasonCode.isEmpty()
                                ? "DISMISSED" : reasonCode,
                        explanation == null ? "" : explanation,
                        TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE);
            }
        });
        sheet.show(getParentFragmentManager(), "overdue_review");
    }

    private void showQuickAddSheet() {
        if (categories.isEmpty()) {
            ((MainActivity) requireActivity()).openTaskEditor(0L);
            return;
        }
        QuickAddBottomSheet sheet = new QuickAddBottomSheet();
        sheet.setCategories(categories);
        sheet.setListener((title, categoryId, time, priority) ->
                viewModel.saveQuickTask(title, categoryId, time, priority));
        sheet.show(getParentFragmentManager(), "quick_add");
    }

    private void submitQuickAdd() {        String title = quickAddInput.getText() == null
                ? "" : quickAddInput.getText().toString().trim();
        if (title.isEmpty()) {
            return;
        }
        if (categories.isEmpty()) {
            ((MainActivity) requireActivity()).openTaskEditor(0L);
            return;
        }
        viewModel.saveQuickTask(title, categories.get(0).id);
        quickAddInput.setText("");
        quickAddInput.clearFocus();
        View keyboardTarget = requireView();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) requireContext()
                        .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(keyboardTarget.getWindowToken(), 0);
        }
    }

    private void showReminders() {        HomeData data = viewModel.getHomeData().getValue();
        List<TaskWithCategory> reminders = data == null
                ? Collections.emptyList() : data.reminders;
        if (reminders.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.notifications_title)
                    .setMessage(R.string.no_notifications)
                    .setPositiveButton(R.string.close, null)
                    .show();
            return;
        }
        String[] labels = new String[reminders.size()];
        for (int i = 0; i < reminders.size(); i++) {
            TaskWithCategory item = reminders.get(i);
            labels[i] = item.task.title + " · "
                    + DateUtils.formatTime(item.task.reminderTime);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.upcoming_reminders)
                .setItems(labels, (dialog, which) ->
                        ((MainActivity) requireActivity())
                                .openTaskEditor(reminders.get(which).task.id,
                                        reminders.get(which).displayDate))
                .setNegativeButton(R.string.close, null)
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() == null) {
            return;
        }
        greeting.setText(buildGreeting());
        dateLabel.setText(DateUtils.formatFullDate(LocalDate.now()));
        viewModel.refresh();
    }

    private String buildGreeting() {
        String hello = DateUtils.greetingForHour(java.time.LocalTime.now().getHour());
        String name = ThemeManager.getDisplayName(requireContext());
        return name.isEmpty()
                ? getString(R.string.greeting_plain, hello)
                : getString(R.string.greeting_named, hello, name);
    }

    @Override
    public void onTaskClick(TaskWithCategory item) {
        ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
    }

    @Override
    public void onStatusClick(TaskWithCategory item) {
        viewModel.toggleDone(item);
    }

    @Override
    public void onPrimaryAction(TaskWithCategory item) {
        viewModel.primaryAction(item);
    }

    @Override
    public void onAddNote(TaskWithCategory item) {
        ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
    }

    @Override
    public void onShowTimeline(TaskWithCategory item) {
        ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
    }

    @Override
    public void onFavoriteClick(TaskWithCategory item) {
        viewModel.toggleFavorite(item);
    }

    @Override
    public void onMoreClick(TaskWithCategory item, View anchor) {
        TaskActions.showOptions(requireActivity(), item, categories, actionListener());
    }

    @Override
    public void onTaskLongClick(TaskWithCategory item) {
        TaskActions.confirmDelete(requireActivity(), item, actionListener());
    }

    private TaskActions.Listener actionListener() {
        return new TaskActions.Listener() {
            @Override
            public void onEdit(TaskWithCategory item) {
                ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
            }

            @Override
            public void onSetStatus(TaskWithCategory item, String status) {
                viewModel.setStatus(item, status);
            }

            @Override
            public void onToggleFavorite(TaskWithCategory item) {
                viewModel.toggleFavorite(item);
            }

            @Override
            public void onChangeCategory(TaskWithCategory item, long categoryId) {
                viewModel.changeCategory(item, categoryId);
            }

            @Override
            public void onDelete(TaskWithCategory item) {
                viewModel.deleteTask(item);
            }

            @Override
            public void onSkipToday(TaskWithCategory item) {
                viewModel.skipTodayWithUndo(item);
            }

            @Override
            public void onPauseHabit(TaskWithCategory item, java.time.LocalDate resumeDate) {
                viewModel.pauseHabit(item, resumeDate);
            }

            @Override
            public void onAddNote(TaskWithCategory item) {
                ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
            }

            @Override
            public void onShowTimeline(TaskWithCategory item) {
                ((MainActivity) requireActivity()).openTaskEditor(item.task.id, item.displayDate);
            }
        };
    }

    /**
     * Binds the running-session snapshot to the Home card. Kept separate from the fragment
     * so the Chronometer base calculation can be tested without launching the whole screen.
     */
    static final class ActiveTimerHolder {

        final View root;
        final TextView title;
        final TextView nextAction;
        final Chronometer chronometer;

        ActiveTimerHolder(View root) {
            this.root = root;
            this.title = root.findViewById(R.id.active_task_title);
            this.nextAction = root.findViewById(R.id.active_task_next_action);
            this.chronometer = root.findViewById(R.id.active_task_chronometer);
        }

        void bind(ActiveTimer timer) {
            if (timer == null) {
                chronometer.stop();
                root.setVisibility(View.GONE);
                return;
            }
            root.setVisibility(View.VISIBLE);
            title.setText(timer.taskTitle);
            if (timer.nextAction.isEmpty()) {
                nextAction.setVisibility(View.GONE);
            } else {
                nextAction.setVisibility(View.VISIBLE);
                nextAction.setText(timer.nextAction);
            }
            long elapsed = Math.max(0L, timer.elapsedMillis);
            chronometer.stop();
            chronometer.setBase(SystemClock.elapsedRealtime() - elapsed);
            chronometer.start();
        }
    }
}

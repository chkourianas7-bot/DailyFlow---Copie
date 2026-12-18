package com.dailyflow.app.ui.tasks;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.TaskFilter;
import com.dailyflow.app.data.model.TaskGroup;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.ui.adapters.TaskGroupAdapter;
import com.dailyflow.app.ui.common.SwipeToComplete;
import com.dailyflow.app.ui.common.TaskActions;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.TaskViewModel;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.Collections;
import java.util.List;

public class TasksFragment extends Fragment implements TaskGroupAdapter.Listener {

    private TaskViewModel viewModel;
    private TaskGroupAdapter adapter;
    private List<CategoryEntity> categories = Collections.emptyList();

    private LinearLayout searchContainer;
    private EditText searchInput;
    private LinearLayout emptyState;
    private ChipGroup filterChips;
    private boolean bindingFilter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_tasks, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(TaskViewModel.class);

        searchContainer = view.findViewById(R.id.search_container);
        searchInput = view.findViewById(R.id.search_input);
        emptyState = view.findViewById(R.id.tasks_empty);
        filterChips = view.findViewById(R.id.filter_chips);

        RecyclerView recycler = view.findViewById(R.id.tasks_recycler);
        adapter = new TaskGroupAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);
        new ItemTouchHelper(new SwipeToComplete(requireContext(),
                adapter::taskAt, viewModel::toggleDone))
                .attachToRecyclerView(recycler);

        view.findViewById(R.id.btn_search).setOnClickListener(view1 ->
                toggleSearch(true));
        view.findViewById(R.id.btn_close_search).setOnClickListener(view1 ->
                toggleSearch(false));
        view.findViewById(R.id.btn_tasks_more).setOnClickListener(this::showMoreMenu);
        view.findViewById(R.id.btn_empty_tasks_add).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openTaskEditor(0L));

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                viewModel.setQuery(text == null ? "" : text.toString());
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
        searchInput.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchInput.clearFocus();
                return true;
            }
            return false;
        });

        filterChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (bindingFilter || checkedIds.isEmpty()) {
                return;
            }
            viewModel.setFilter(filterFor(checkedIds.get(0)));
        });

        viewModel.getCategories().observe(getViewLifecycleOwner(), list -> {
            categories = list == null ? Collections.emptyList() : list;
        });
        viewModel.getGroups().observe(getViewLifecycleOwner(), this::bind);
        viewModel.getFilter().observe(getViewLifecycleOwner(), this::bindFilter);
        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                UiUtils.showMessage(requireView(), message);
                viewModel.clearMessage();
            }
        });
        viewModel.getConflict().observe(getViewLifecycleOwner(), this::showConflictDialog);
    }

    private void bind(List<TaskGroup> groups) {
        if (getView() == null) {
            return;
        }
        adapter.submit(groups);
        boolean empty = groups == null || groups.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void bindFilter(TaskFilter filter) {
        bindingFilter = true;
        int id;
        if (filter == null) {
            id = R.id.chip_all;
        } else {
            switch (filter) {
                case TODO:
                    id = R.id.chip_todo;
                    break;
                case IN_PROGRESS:
                    id = R.id.chip_progress;
                    break;
                case DONE:
                    id = R.id.chip_done;
                    break;
                case ALL:
                default:
                    id = R.id.chip_all;
                    break;
            }
        }
        filterChips.check(id);
        bindingFilter = false;
    }

    private TaskFilter filterFor(int chipId) {
        if (chipId == R.id.chip_todo) {
            return TaskFilter.TODO;
        }
        if (chipId == R.id.chip_progress) {
            return TaskFilter.IN_PROGRESS;
        }
        if (chipId == R.id.chip_done) {
            return TaskFilter.DONE;
        }
        return TaskFilter.ALL;
    }

    private void showConflictDialog(LifecycleResult conflict) {
        if (conflict == null || getContext() == null) {
            return;
        }
        String running = conflict.activeTaskTitle == null
                || conflict.activeTaskTitle.trim().isEmpty()
                ? getString(R.string.timer_conflict_unknown_task)
                : conflict.activeTaskTitle;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.timer_conflict_title)
                .setMessage(getString(R.string.timer_conflict_message, running))
                .setPositiveButton(R.string.timer_conflict_confirm,
                        (dialog, which) -> viewModel.switchToConflictingTask())
                .setNegativeButton(R.string.close,
                        (dialog, which) -> viewModel.clearConflict())
                .setOnCancelListener(dialog -> viewModel.clearConflict())
                .show();
    }

    private void toggleSearch(boolean show) {
        searchContainer.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            searchInput.requestFocus();
            searchInput.post(() -> {
                android.view.inputmethod.InputMethodManager keyboard =
                        (android.view.inputmethod.InputMethodManager) requireContext()
                                .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (keyboard != null) {
                    keyboard.showSoftInput(searchInput,
                            android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                }
            });
        } else {
            searchInput.setText("");
            searchInput.clearFocus();
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager) requireContext()
                            .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            }
        }
    }

    private void showMoreMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor, Gravity.END);
        popup.inflate(R.menu.menu_tasks);
        popup.getMenu().findItem(R.id.action_favorites)
                .setTitle(viewModel.isFavoritesOnly()
                        ? R.string.hide_favorites : R.string.show_favorites);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_favorites) {
                viewModel.toggleFavoritesOnly();
                return true;
            }
            if (item.getItemId() == R.id.action_manage_categories) {
                ((MainActivity) requireActivity()).openCategories();
                return true;
            }
            if (item.getItemId() == R.id.action_task_groups) {
                ((MainActivity) requireActivity()).showGroupsTab();
                return true;
            }
            return false;
        });
        popup.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refresh();
        }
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
                viewModel.skipToday(item);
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
}

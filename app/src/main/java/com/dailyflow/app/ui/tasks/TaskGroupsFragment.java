package com.dailyflow.app.ui.tasks;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.ui.adapters.TaskGroupCardAdapter;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.viewmodel.TaskGroupViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;

/** Dedicated Task Groups screen: create, open, edit and delete groups. */
public class TaskGroupsFragment extends Fragment
        implements TaskGroupCardAdapter.Listener {

    private TaskGroupViewModel viewModel;
    private TaskGroupCardAdapter adapter;
    private RecyclerView recycler;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_task_groups, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(TaskGroupViewModel.class);

        recycler = view.findViewById(R.id.groups_recycler);
        adapter = new TaskGroupCardAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        view.findViewById(R.id.btn_groups_add).setOnClickListener(v -> showGroupEditor(null));
        view.findViewById(R.id.btn_empty_groups_add).setOnClickListener(v -> showGroupEditor(null));

        viewModel.getGroups().observe(getViewLifecycleOwner(), this::bind);
        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                com.dailyflow.app.utils.UiUtils.showMessage(requireView(), message);
                viewModel.clearMessage();
            }
        });
    }

    private void bind(List<TaskGroupEntity> groups) {
        if (getView() == null || recycler == null) {
            return;
        }
        List<TaskGroupEntity> list = groups == null ? Collections.emptyList() : groups;
        android.util.SparseIntArray counts = new android.util.SparseIntArray();
        for (TaskGroupEntity g : list) {
            counts.put((int) g.id, viewModel.countTasksInGroup(g.id));
        }
        adapter.submit(list, counts);
        boolean empty = list.isEmpty();
        getView().findViewById(R.id.groups_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            // no-op: observeTaskGroups is already live
        }
    }

    @Override
    public void onGroupClick(TaskGroupEntity group) {
        ((MainActivity) requireActivity()).showGroupsTab();
        ((MainActivity) requireActivity()).openGroupDetail(group.id);
    }

    @Override
    public void onGroupEditClick(TaskGroupEntity group) {
        showGroupEditor(group);
    }

    @Override
    public void onGroupDeleteClick(TaskGroupEntity group) {
        showDeleteConfirm(group);
    }

    private void showGroupEditor(@Nullable TaskGroupEntity group) {
        boolean editing = group != null;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        builder.setTitle(editing ? R.string.edit_group : R.string.create_group);

        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setHint(R.string.group_name_hint);
        input.setText(group == null ? "" : group.name);
        input.setPadding(
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 16),
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12),
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 16),
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12));
        builder.setView(input);

        // Colour chips: reuse the 8 Taskfern list colours.
        final int[] colours = {
                R.color.df_list_0, R.color.df_list_1, R.color.df_list_2, R.color.df_list_3,
                R.color.df_list_4, R.color.df_list_5, R.color.df_list_6, R.color.df_list_7
        };
        final int selected[] = {group == null ? 0 : groupColourIndex(group.color)};

        android.widget.LinearLayout colourRow = new android.widget.LinearLayout(requireContext());
        colourRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        colourRow.setPadding(
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12),
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12),
                com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12),
                0);
        for (int i = 0; i < colours.length; i++) {
            final int index = i;
            android.view.View chip = new android.view.View(requireContext());
            int size = com.dailyflow.app.utils.UiUtils.dp(requireContext(), 36);
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(size, size);
            lp.setMargins(0, 0, com.dailyflow.app.utils.UiUtils.dp(requireContext(), 8), 0);
            chip.setLayoutParams(lp);
            chip.setBackgroundResource(colours[i]);
            chip.setClipToOutline(true);
            chip.setTag(i);
            chip.setOnClickListener(v -> {
                selected[0] = (Integer) v.getTag();
                refreshChipSelection(colourRow, selected[0]);
            });
            colourRow.addView(chip);
        }
        refreshChipSelection(colourRow, selected[0]);

        android.widget.LinearLayout container = new android.widget.LinearLayout(requireContext());
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(0, com.dailyflow.app.utils.UiUtils.dp(requireContext(), 12), 0, 0);
        container.addView(colourRow);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (name.isEmpty()) {
                com.dailyflow.app.utils.UiUtils.showMessage(
                        requireView(), requireContext().getString(R.string.group_name_required));
                return;
            }
            TaskGroupEntity entity = new TaskGroupEntity(
                    name,
                    requireContext().getString(colours[selected[0]]),
                    "group",
                    group == null ? 0 : group.position,
                    group == null ? com.dailyflow.app.utils.DateUtils.nowIsoDateTime()
                            : group.createdAt);
            if (editing) {
                entity.id = group.id;
            }
            viewModel.saveGroup(entity, result -> {});
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private int groupColourIndex(String color) {
        // Map stored hex to nearest palette index; default 0.
        if (color == null) {
            return 0;
        }
        switch (color.toLowerCase()) {
            case "#2f6b4f": return 0;
            case "#256a7c": return 1;
            case "#5a5891": return 2;
            case "#9a5a3a": return 3;
            case "#b0475e": return 4;
            case "#8a6d1f": return 5;
            case "#4e6a2c": return 6;
            case "#4a5c6a": return 7;
            default: return 0;
        }
    }

    private void refreshChipSelection(android.widget.LinearLayout row, int selectedIndex) {
        for (int i = 0; i < row.getChildCount(); i++) {
            android.view.View chip = row.getChildAt(i);
            boolean selected = i == selectedIndex;
            chip.setAlpha(selected ? 1f : 0.6f);
            chip.setSelected(selected);
        }
    }

    private void showDeleteConfirm(TaskGroupEntity group) {
        int count = viewModel.countTasksInGroup(group.id);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        builder.setTitle(R.string.delete_group_title);
        if (count > 0) {
            builder.setMessage(requireContext().getString(
                    R.string.delete_group_warning, count));
            builder.setPositiveButton(R.string.delete_tasks,
                    (dialog, which) -> viewModel.deleteGroup(group.id, true, result -> {}));
            builder.setNeutralButton(R.string.keep_tasks,
                    (dialog, which) -> viewModel.deleteGroup(group.id, false, result -> {}));
        } else {
            builder.setMessage(R.string.group_deleted);
            builder.setPositiveButton(R.string.delete_tasks,
                    (dialog, which) -> viewModel.deleteGroup(group.id, false, result -> {}));
        }
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }
}

package com.dailyflow.app.ui.tasks;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.ui.adapters.TaskGroupTaskAdapter;
import com.dailyflow.app.ui.common.TaskActions;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.TaskGroupViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;

/** Shows the routed tasks inside a single task group, with route/unroute actions. */
public class TaskGroupDetailFragment extends Fragment
        implements TaskGroupTaskAdapter.Listener {

    private static final String ARG_GROUP_ID = "group_id";

    private TaskGroupViewModel viewModel;
    private TaskGroupTaskAdapter adapter;
    private long groupId;
    private RecyclerView recycler;

    public static TaskGroupDetailFragment newInstance(long groupId) {
        TaskGroupDetailFragment fragment = new TaskGroupDetailFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_GROUP_ID, groupId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_task_group_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(TaskGroupViewModel.class);

        if (getArguments() != null) {
            groupId = getArguments().getLong(ARG_GROUP_ID, 0);
        }

        TextView title = view.findViewById(R.id.group_detail_title);
        TextView subtitle = view.findViewById(R.id.group_detail_subtitle);
        view.findViewById(R.id.btn_group_back).setOnClickListener(v ->
                ((MainActivity) requireActivity()).navigateGroups());
        view.findViewById(R.id.btn_group_edit).setOnClickListener(v -> showGroupEditor());

        recycler = view.findViewById(R.id.group_tasks_recycler);
        adapter = new TaskGroupTaskAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        viewModel.getTasksForOpenGroup().observe(getViewLifecycleOwner(), this::bind);
        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                UiUtils.showMessage(requireView(), message);
                viewModel.clearMessage();
            }
        });

        // Load group metadata synchronously for the header.
        TaskGroupEntity group = viewModel.getGroupSync(groupId);
        if (group != null) {
            title.setText(group.name);
            subtitle.setText(requireContext().getString(R.string.group_tasks_total,
                    viewModel.countTasksInGroup(groupId)));
        }
    }

    private void bind(List<TaskEntity> tasks) {
        if (getView() == null || recycler == null) {
            return;
        }
        List<TaskEntity> list = tasks == null ? Collections.emptyList() : tasks;
        adapter.submit(list);
        boolean empty = list.isEmpty();
        getView().findViewById(R.id.group_empty).setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.openGroup(groupId);
        if (getView() != null) {
            TextView subtitle = getView().findViewById(R.id.group_detail_subtitle);
            if (subtitle != null) {
                subtitle.setText(requireContext().getString(R.string.group_tasks_total,
                        viewModel.countTasksInGroup(groupId)));
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        viewModel.closeGroup();
    }

    @Override
    public void onTaskClick(TaskEntity task) {
        ((MainActivity) requireActivity()).openTaskEditor(task.id, null);
    }

    @Override
    public void onUnrouteClick(TaskEntity task) {
        viewModel.routeTask(task.id, null, result -> {});
    }

    @Override
    public void onMoreClick(TaskEntity task, View anchor) {
        TaskActions.showGroupOptions(requireActivity(), task, new TaskActions.GroupListener() {
            @Override
            public void onUnroute(TaskEntity task) {
                viewModel.routeTask(task.id, null, result -> {});
            }
        });
    }

    private void showGroupEditor() {
        TaskGroupEntity group = viewModel.getGroupSync(groupId);
        if (group == null) {
            return;
        }
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        builder.setTitle(R.string.edit_group);

        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setHint(R.string.group_name_hint);
        input.setText(group.name);
        input.setPadding(
                UiUtils.dp(requireContext(), 16),
                UiUtils.dp(requireContext(), 12),
                UiUtils.dp(requireContext(), 16),
                UiUtils.dp(requireContext(), 12));
        builder.setView(input);

        final int[] colours = {
                R.color.df_list_0, R.color.df_list_1, R.color.df_list_2, R.color.df_list_3,
                R.color.df_list_4, R.color.df_list_5, R.color.df_list_6, R.color.df_list_7
        };
        final int selected[] = {groupColourIndex(group.color)};

        android.widget.LinearLayout colourRow = new android.widget.LinearLayout(requireContext());
        colourRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        colourRow.setPadding(
                UiUtils.dp(requireContext(), 12),
                UiUtils.dp(requireContext(), 12),
                UiUtils.dp(requireContext(), 12),
                0);
        for (int i = 0; i < colours.length; i++) {
            final int index = i;
            android.view.View chip = new android.view.View(requireContext());
            int size = UiUtils.dp(requireContext(), 36);
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(size, size);
            lp.setMargins(0, 0, UiUtils.dp(requireContext(), 8), 0);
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
        container.setPadding(0, UiUtils.dp(requireContext(), 12), 0, 0);
        container.addView(colourRow);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (name.isEmpty()) {
                UiUtils.showMessage(requireView(),
                        requireContext().getString(R.string.group_name_required));
                return;
            }
            TaskGroupEntity entity = new TaskGroupEntity(
                    name,
                    requireContext().getString(colours[selected[0]]),
                    "group",
                    group.position,
                    group.createdAt);
            entity.id = group.id;
            viewModel.saveGroup(entity, result -> {});
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private int groupColourIndex(String color) {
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
}

package com.dailyflow.app.ui.main;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.dailyflow.app.R;
import com.dailyflow.app.reminders.NotificationHelper;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.ui.categories.CategoriesActivity;
import com.dailyflow.app.ui.home.HomeFragment;
import com.dailyflow.app.ui.notes.NotesActivity;
import com.dailyflow.app.ui.profile.ProfileFragment;
import com.dailyflow.app.ui.progress.ProgressFragment;
import com.dailyflow.app.ui.tasks.TaskEditorActivity;
import com.dailyflow.app.ui.tasks.TaskGroupDetailFragment;
import com.dailyflow.app.ui.tasks.TaskGroupsFragment;
import com.dailyflow.app.ui.tasks.TasksFragment;
import com.dailyflow.app.utils.ThemeManager;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.time.LocalDate;

public class MainActivity extends AppCompatActivity {

    public static final String TAG_HOME = "tab_home";
    public static final String TAG_TASKS = "tab_tasks";
    public static final String TAG_GROUPS = "tab_groups";
    public static final String TAG_PROGRESS = "tab_progress";
    public static final String TAG_PROFILE = "tab_profile";

    private static final String STATE_TAB = "state_current_tab";

    private String currentTag = TAG_HOME;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        ThemeManager.applySystemBars(this);

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    ThemeManager.setAskedNotificationPermission(this, true);
                    if (granted) {
                        ThemeManager.setNotificationsEnabled(this, true);
                        ReminderScheduler.rescheduleAll(this);
                    } else {
                        ThemeManager.setNotificationsEnabled(this, false);
                    }
                });

        setupNavigation();
        setupFab();

        String initial = savedInstanceState == null
                ? TAG_HOME : savedInstanceState.getString(STATE_TAB, TAG_HOME);
        showTab(initial, true);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!TAG_HOME.equals(currentTag)) {
                    showTab(TAG_HOME, false);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        requestNotificationPermissionIfNeeded();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_TAB, currentTag);
    }

    @Override
    protected void onResume() {
        super.onResume();
        com.dailyflow.app.widget.TodayWidgetProvider.refresh(this);
    }

    private void setupNavigation() {
        findViewById(R.id.nav_home).setOnClickListener(view -> showTab(TAG_HOME, false));
        findViewById(R.id.nav_tasks).setOnClickListener(view -> showTab(TAG_TASKS, false));
        findViewById(R.id.nav_groups).setOnClickListener(view -> showTab(TAG_GROUPS, false));
        findViewById(R.id.nav_progress).setOnClickListener(view -> showTab(TAG_PROGRESS, false));
        findViewById(R.id.nav_profile).setOnClickListener(view -> showTab(TAG_PROFILE, false));
        findViewById(R.id.nav_add).setOnClickListener(view -> openTaskEditor(0L));
    }

    private void setupFab() {
        FloatingActionButton fab = findViewById(R.id.fab_add);
        fab.setOnClickListener(view -> openTaskEditor(0L));
    }

    private void showTab(String tag, boolean initial) {
        if (!initial && tag.equals(currentTag)) {
            return;
        }
        Fragment target = getSupportFragmentManager().findFragmentByTag(tag);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (target == null) {
            target = createFragment(tag);
            transaction.add(R.id.fragment_container, target, tag);
        }
        for (Fragment fragment : getSupportFragmentManager().getFragments()) {
            if (fragment != target) {
                transaction.hide(fragment);
            }
        }
        transaction.show(target);
        transaction.commitNowAllowingStateLoss();

        currentTag = tag;
        updateNavSelection();
        updateBottomBarVisibility(tag);
    }

    private Fragment createFragment(String tag) {
        switch (tag) {
            case TAG_TASKS:
                return new TasksFragment();
            case TAG_GROUPS:
                return new TaskGroupsFragment();
            case TAG_PROGRESS:
                return new ProgressFragment();
            case TAG_PROFILE:
                return new ProfileFragment();
            case TAG_HOME:
            default:
                return new HomeFragment();
        }
    }

    private void updateNavSelection() {
        int[] ids = {R.id.nav_home, R.id.nav_tasks, R.id.nav_groups,
                R.id.nav_progress, R.id.nav_profile};
        String[] tags = {TAG_HOME, TAG_TASKS, TAG_GROUPS, TAG_PROGRESS, TAG_PROFILE};
        for (int i = 0; i < ids.length; i++) {
            View item = findViewById(ids[i]);
            boolean selected = tags[i].equals(currentTag);
            item.setSelected(selected);
            item.setActivated(selected);
        }
    }

    private void updateBottomBarVisibility(String tag) {
        // The five-item navigation stays available on every main screen.
        View bottomView = findViewById(R.id.bottom_nav);
        bottomView.setVisibility(View.VISIBLE);
    }

    public void openTaskEditor(long taskId) {
        openTaskEditor(taskId, null);
    }

    /**
     * Opens the editor for a specific occurrence. Passing {@code null} keeps the
     * generic entry points' fallback (today, or the task's own start date).
     */
    public void openTaskEditor(long taskId, @Nullable LocalDate occurrenceDate) {
        Intent intent = new Intent(this, TaskEditorActivity.class);
        if (taskId > 0) {
            intent.putExtra(TaskEditorActivity.EXTRA_TASK_ID, taskId);
        }
        if (occurrenceDate != null) {
            intent.putExtra(TaskEditorActivity.EXTRA_OCCURRENCE_DATE,
                    occurrenceDate.toString());
        }
        startActivity(intent);
    }

    public void openNotes() {
        startActivity(new Intent(this, NotesActivity.class));
    }

    public void openReading() {
        startActivity(new Intent(this, com.dailyflow.app.ui.reading.ReadingActivity.class));
    }

    public void openCategories() {
        startActivity(new Intent(this, CategoriesActivity.class));
    }

    public void navigateHome() {
        showTab(TAG_HOME, false);
    }

    public void navigateTasks() {
        showTab(TAG_TASKS, false);
    }

    public void showProgressTab() {
        showTab(TAG_PROGRESS, false);
    }

    public void showTasksTab() {
        showTab(TAG_TASKS, false);
    }

    public void showGroupsTab() {
        showTab(TAG_GROUPS, false);
    }

    public void navigateGroups() {
        showTab(TAG_GROUPS, false);
    }

    public void openGroupDetail(long groupId) {
        showTab(TAG_GROUPS, false);
        TaskGroupsFragment groups = (TaskGroupsFragment)
                getSupportFragmentManager().findFragmentByTag(TAG_GROUPS);
        if (groups != null) {
            // Group detail opening is handled by TaskGroupsFragment's listener via the
            // fragment transaction below; keep this as a navigation entry point.
        }
        android.os.Bundle args = new android.os.Bundle();
        args.putLong("group_id", groupId);
        TaskGroupDetailFragment detail = new TaskGroupDetailFragment();
        detail.setArguments(args);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, detail, TAG_GROUPS + "_detail")
                .addToBackStack(null)
                .commitAllowingStateLoss();
        currentTag = TAG_GROUPS;
        updateNavSelection();
        updateBottomBarVisibility(TAG_GROUPS);
    }

    public void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (!ThemeManager.hasAskedNotificationPermission(this)
                && ThemeManager.notificationsEnabled(this)) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    public void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else if (!NotificationHelper.canPostNotifications(this)) {
            ThemeManager.setNotificationsEnabled(this, false);
        }
    }
}

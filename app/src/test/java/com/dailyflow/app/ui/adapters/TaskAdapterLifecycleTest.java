package com.dailyflow.app.ui.adapters;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.utils.UiUtils;
import com.google.android.material.button.MaterialButton;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.util.Collections;

/** Guards the status pill and the state-dependent primary action on a task card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskAdapterLifecycleTest {

    private Context themed;
    private FrameLayout parent;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        themed = new ContextThemeWrapper(context, R.style.Theme_DailyFlow);
        parent = new FrameLayout(themed);
    }

    @Test
    public void openStatusesShowTheirPrimaryAction() {
        assertPrimaryAction(TaskEntity.STATUS_TODO, "Start");
        assertPrimaryAction(TaskEntity.STATUS_IN_PROGRESS, "Pause");
        assertPrimaryAction(TaskEntity.STATUS_PAUSED, "Resume");
    }

    @Test
    public void terminalStatusesShowReopen() {
        assertPrimaryAction(TaskEntity.STATUS_DONE, "Reopen");
        assertPrimaryAction(TaskEntity.STATUS_CANCELLED, "Reopen");
        assertPrimaryAction(TaskEntity.STATUS_SKIPPED, "Reopen");
    }

    @Test
    public void primaryActionNotifiesTheListener() {
        RecordingListener listener = new RecordingListener();
        TaskWithCategory item = item(TaskEntity.STATUS_PAUSED);
        View row = bind(item, listener);

        row.findViewById(R.id.task_primary_action).performClick();

        assertSame(item, listener.primaryItem);
    }

    @Test
    public void pausedAndCancelledPillsUseDistinctContainers() {
        View paused = bind(item(TaskEntity.STATUS_PAUSED), new RecordingListener());
        View cancelled = bind(item(TaskEntity.STATUS_CANCELLED), new RecordingListener());

        TextView pausedPill = paused.findViewById(R.id.task_pill);
        TextView cancelledPill = cancelled.findViewById(R.id.task_pill);
        assertEquals("Paused", pausedPill.getText().toString());
        assertEquals("Cancelled", cancelledPill.getText().toString());

        int todoContainer = UiUtils.statusContainerColor(themed, TaskEntity.STATUS_TODO);
        assertNotEquals(todoContainer,
                UiUtils.statusContainerColor(themed, TaskEntity.STATUS_PAUSED));
        assertNotEquals(todoContainer,
                UiUtils.statusContainerColor(themed, TaskEntity.STATUS_CANCELLED));
    }

    @Test
    public void cancelledAndSkippedTitlesAreMuted() {
        int muted = ContextCompat.getColor(themed, R.color.df_text_secondary);
        int primary = ContextCompat.getColor(themed, R.color.df_text_primary);

        TextView cancelledTitle = bind(item(TaskEntity.STATUS_CANCELLED),
                new RecordingListener()).findViewById(R.id.task_title);
        TextView skippedTitle = bind(item(TaskEntity.STATUS_SKIPPED),
                new RecordingListener()).findViewById(R.id.task_title);
        TextView todoTitle = bind(item(TaskEntity.STATUS_TODO),
                new RecordingListener()).findViewById(R.id.task_title);

        assertEquals(muted, cancelledTitle.getCurrentTextColor());
        assertEquals(muted, skippedTitle.getCurrentTextColor());
        assertEquals(primary, todoTitle.getCurrentTextColor());
    }

    private void assertPrimaryAction(String status, String expected) {
        View row = bind(item(status), new RecordingListener());
        MaterialButton button = row.findViewById(R.id.task_primary_action);
        assertTrue(button.getVisibility() == View.VISIBLE);
        assertEquals(expected, button.getText().toString());
    }

    private View bind(TaskWithCategory item, TaskAdapter.Listener listener) {
        TaskAdapter adapter = new TaskAdapter(listener);
        adapter.submit(Collections.singletonList(item));
        RecyclerView.ViewHolder holder = adapter.onCreateViewHolder(parent, 0);
        adapter.onBindViewHolder((TaskAdapter.TaskViewHolder) holder, 0);
        return holder.itemView;
    }

    private static TaskWithCategory item(String status) {
        TaskEntity task = new TaskEntity();
        task.id = 7L;
        task.title = "Write the outline";
        task.status = status;
        task.startDate = "2026-05-20";

        CategoryEntity category = new CategoryEntity("Work", "#258B55", "work", "");
        category.id = 1L;

        return new TaskWithCategory(task, category, status,
                LocalDate.of(2026, 5, 20), false, true);
    }

    private static class RecordingListener implements TaskAdapter.Listener {
        TaskWithCategory primaryItem;

        @Override
        public void onTaskClick(TaskWithCategory item) {
        }

        @Override
        public void onStatusClick(TaskWithCategory item) {
        }

        @Override
        public void onFavoriteClick(TaskWithCategory item) {
        }

        @Override
        public void onMoreClick(TaskWithCategory item, View anchor) {
        }

        @Override
        public void onTaskLongClick(TaskWithCategory item) {
        }

        @Override
        public void onPrimaryAction(TaskWithCategory item) {
            primaryItem = item;
        }
    }
}

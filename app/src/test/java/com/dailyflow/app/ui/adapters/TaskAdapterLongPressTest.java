package com.dailyflow.app.ui.adapters;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.TaskWithCategory;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

/** Guards the long-press-to-delete wiring shared by Home and Tasks. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskAdapterLongPressTest {

    private static TaskWithCategory task() {
        TaskEntity task = new TaskEntity();
        task.id = 7L;
        task.title = "Read ten pages";
        task.status = TaskEntity.STATUS_TODO;
        task.startDate = "2026-05-20";

        CategoryEntity category = new CategoryEntity("Home", "#258B55", "home", "");
        category.id = 1L;

        return new TaskWithCategory(task, category, TaskEntity.STATUS_TODO,
                LocalDate.of(2026, 5, 20), false, true);
    }

    @Test
    public void longPressNotifiesListenerWithoutOpeningTheEditor() {
        Context context = ApplicationProvider.getApplicationContext();
        Context themed = new ContextThemeWrapper(context, R.style.Theme_DailyFlow);
        View view = LayoutInflater.from(themed)
                .inflate(R.layout.item_task, new FrameLayout(themed), false);

        AtomicBoolean longPressed = new AtomicBoolean(false);
        AtomicBoolean clicked = new AtomicBoolean(false);
        TaskAdapter.Listener listener = new TaskAdapter.Listener() {
            @Override
            public void onTaskClick(TaskWithCategory item) {
                clicked.set(true);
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
                longPressed.set(true);
            }
        };

        TaskWithCategory item = task();
        new TaskAdapter.TaskViewHolder(view).bind(item, listener, true);

        assertTrue("A bound task row must consume the long press", view.performLongClick());
        assertTrue("The long press must reach the delete handler", longPressed.get());
        assertFalse("A long press must not also open the task editor", clicked.get());
    }
}

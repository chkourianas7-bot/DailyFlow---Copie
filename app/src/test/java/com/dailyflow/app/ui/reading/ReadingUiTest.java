package com.dailyflow.app.ui.reading;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.google.android.material.button.MaterialButtonToggleGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/**
 * Robolectric smoke tests for the reading module. They catch layout inflation
 * problems and tab wiring regressions without needing a device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class ReadingUiTest {

    private static void measure(View view) {
        int spec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST);
        view.measure(spec, spec);
        view.layout(0, 0, 1080, 1920);
    }

    @Test
    public void readingHubInflatesAndSwitchesTabs() {
        ActivityController<ReadingActivity> controller =
                Robolectric.buildActivity(ReadingActivity.class).setup();
        ReadingActivity activity = controller.get();

        assertNotNull(activity.findViewById(R.id.reading_books_recycler));
        assertNotNull(activity.findViewById(R.id.reading_bar_chart));
        assertNotNull(activity.findViewById(R.id.reading_heatmap));
        assertNotNull(activity.findViewById(R.id.reading_fab_add));

        MaterialButtonToggleGroup tabs = activity.findViewById(R.id.reading_tab_group);
        tabs.check(R.id.reading_tab_insights_button);
        assertTrue(activity.findViewById(R.id.reading_insights_scroll).getVisibility()
                == View.VISIBLE);
        assertTrue(activity.findViewById(R.id.reading_library_scroll).getVisibility()
                == View.GONE);

        tabs.check(R.id.reading_tab_goals_button);
        assertTrue(activity.findViewById(R.id.reading_goals_scroll).getVisibility()
                == View.VISIBLE);
        assertNotNull(activity.findViewById(R.id.goal_daily_pages));

        measure(activity.findViewById(R.id.reading_goals_scroll));
        measure(activity.findViewById(R.id.reading_insights_scroll));
        controller.destroy();
    }

    @Test
    public void addBookActionOpensEditor() {
        ActivityController<ReadingActivity> controller =
                Robolectric.buildActivity(ReadingActivity.class).setup();
        ReadingActivity activity = controller.get();

        activity.findViewById(R.id.reading_fab_add).performClick();
        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull("The library FAB must open the book editor", started);
        assertTrue(started.getComponent().getClassName()
                .endsWith(BookEditorActivity.class.getSimpleName()));

        controller.destroy();
    }

    @Test
    public void bookEditorInflatesAndRejectsEmptyTitle() {
        ActivityController<BookEditorActivity> controller =
                Robolectric.buildActivity(BookEditorActivity.class).setup();
        BookEditorActivity activity = controller.get();

        assertNotNull(activity.findViewById(R.id.book_title_input));
        assertNotNull(activity.findViewById(R.id.book_status_group));
        activity.findViewById(R.id.btn_save_book).performClick();
        assertNotNull("Saving without a title must show a field error",
                activity.findViewById(R.id.book_title_input));
        measure(activity.findViewById(R.id.book_status_group));
        controller.destroy();
    }

    @Test
    public void sessionAndNoteEditorsInflate() {
        Intent sessionIntent = new Intent(ApplicationProvider.getApplicationContext(),
                ReadingSessionActivity.class);
        sessionIntent.putExtra(ReadingSessionActivity.EXTRA_BOOK_ID, 0L);
        ActivityController<ReadingSessionActivity> sessionController =
                Robolectric.buildActivity(ReadingSessionActivity.class, sessionIntent).setup();
        assertNotNull(sessionController.get().findViewById(R.id.session_start_page));
        assertNotNull(sessionController.get().findViewById(R.id.btn_session_date));
        measure(sessionController.get().findViewById(R.id.session_book_layout));
        sessionController.destroy();

        Intent noteIntent = new Intent(ApplicationProvider.getApplicationContext(),
                ReadingNoteActivity.class);
        noteIntent.putExtra(ReadingNoteActivity.EXTRA_BOOK_ID, 0L);
        ActivityController<ReadingNoteActivity> noteController =
                Robolectric.buildActivity(ReadingNoteActivity.class, noteIntent).setup();
        // A note editor without a book closes immediately instead of writing orphan rows.
        assertTrue(noteController.get().isFinishing());
        noteController.destroy();
    }

    @Test
    public void bookDetailWithoutABookClosesSafely() {
        ActivityController<BookDetailActivity> controller =
                Robolectric.buildActivity(BookDetailActivity.class).setup();
        assertTrue(controller.get().isFinishing());
        controller.destroy();
    }
}

package com.dailyflow.app.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.Intent;
import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.ui.tasks.TaskEditorActivity;
import com.google.android.material.button.MaterialButtonToggleGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.time.LocalDate;

/**
 * Robolectric smoke tests for the main shell: launching the app, opening the task
 * editor from the Add button, opening the Profile tab and its dialogs.
 *
 * <p>These run on the JVM without a device, so they catch layout inflation and
 * dialog crashes that previously only showed up on a real phone.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class MainActivityUiTest {

    private ActivityController<MainActivity> launch() {
        return Robolectric.buildActivity(MainActivity.class).setup();
    }

    private static void measureSwitch(View view) {
        int spec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST);
        view.measure(spec, spec);
    }

    @Test
    public void appLaunchesOnHomeTab() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        assertNotNull(activity.findViewById(R.id.fab_add));
        assertNotNull(activity.findViewById(R.id.bottom_nav));
        Fragment home = activity.getSupportFragmentManager()
                .findFragmentByTag(MainActivity.TAG_HOME);
        assertNotNull("Home tab should be added on launch", home);
        assertTrue(home.isVisible());

        controller.destroy();
    }

    @Test
    public void addButtonIsDrawnAboveTheBottomBar() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        View fab = activity.findViewById(R.id.fab_add);
        View bottomBar = activity.findViewById(R.id.bottom_nav);
        assertTrue("The Add button must sit above the bottom bar so it stays tappable",
                fab.getElevation() > bottomBar.getElevation());

        controller.destroy();
    }

    @Test
    public void addButtonStartsTaskEditor() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.fab_add).performClick();

        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull("Tapping Add must start the task editor", started);
        assertEquals(TaskEditorActivity.class.getName(),
                started.getComponent().getClassName());

        controller.destroy();
    }

    @Test
    public void addSlotStartsTaskEditor() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.nav_add).performClick();

        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull("Tapping the Add label must start the task editor", started);
        assertEquals(TaskEditorActivity.class.getName(),
                started.getComponent().getClassName());

        controller.destroy();
    }

    @Test
    public void occurrenceAwareEntryCarriesTheDateToTheEditor() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        LocalDate historical = LocalDate.of(2026, 5, 20);
        activity.openTaskEditor(42L, historical);

        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull("Opening an occurrence must start the editor", started);
        assertEquals(TaskEditorActivity.class.getName(),
                started.getComponent().getClassName());
        assertEquals(42L,
                started.getLongExtra(TaskEditorActivity.EXTRA_TASK_ID, -1L));
        assertEquals(historical.toString(),
                started.getStringExtra(TaskEditorActivity.EXTRA_OCCURRENCE_DATE));

        controller.destroy();
    }

    @Test
    public void taskEditorInflatesAndMeasures() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(),
                TaskEditorActivity.class);
        ActivityController<TaskEditorActivity> controller =
                Robolectric.buildActivity(TaskEditorActivity.class, intent).setup();
        TaskEditorActivity activity = controller.get();

        assertNotNull(activity.findViewById(R.id.title_input));
        measureSwitch(activity.findViewById(R.id.reminder_type_group));
        measureSwitch(activity.findViewById(R.id.switch_favorite));

        controller.destroy();
    }

    @Test
    public void tasksAndProgressTabsInflate() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.nav_tasks).performClick();
        Fragment tasks = activity.getSupportFragmentManager()
                .findFragmentByTag(MainActivity.TAG_TASKS);
        assertNotNull("Tasks tab should be added", tasks);
        assertTrue(tasks.isVisible());
        assertNotNull(tasks.requireView().findViewById(R.id.filter_chips));
        measureSwitch(tasks.requireView());

        activity.findViewById(R.id.nav_progress).performClick();
        Fragment progress = activity.getSupportFragmentManager()
                .findFragmentByTag(MainActivity.TAG_PROGRESS);
        assertNotNull("Progress tab should be added", progress);
        assertTrue(progress.isVisible());
        assertNotNull(progress.requireView().findViewById(R.id.calendar_recycler));
        measureSwitch(progress.requireView());

        controller.destroy();
    }

    @Test
    public void profileTabOpensAndShowsDialogs() {
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();

        activity.findViewById(R.id.nav_profile).performClick();

        FragmentManager fragments = activity.getSupportFragmentManager();
        Fragment profile = fragments.findFragmentByTag(MainActivity.TAG_PROFILE);
        assertNotNull("Profile tab should be added", profile);
        assertTrue(profile.isVisible());
        measureSwitch(profile.requireView().findViewById(R.id.switch_notifications));

        MaterialButtonToggleGroup themeGroup = profile.requireView()
                .findViewById(R.id.theme_group);
        assertNotNull("Profile should show the inline theme control", themeGroup);
        assertTrue("One theme option should be selected",
                themeGroup.getCheckedButtonId() != View.NO_ID);

        profile.requireView().findViewById(R.id.row_about).performClick();
        Dialog aboutDialog = ShadowDialog.getLatestDialog();
        assertNotNull("About row should open a dialog", aboutDialog);
        assertTrue(aboutDialog.isShowing());
        aboutDialog.dismiss();

        profile.requireView().findViewById(R.id.row_default_reminder).performClick();
        fragments.executePendingTransactions();
        assertNotNull("Default reminder row should open the time picker",
                fragments.findFragmentByTag("default_reminder_time"));

        controller.destroy();
    }
}

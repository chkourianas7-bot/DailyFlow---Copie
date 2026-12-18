package com.dailyflow.app.ui.tasks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.BootCountProvider;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskLifecycleRepository;
import com.google.android.material.button.MaterialButton;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Guards the task-detail next action, track summary and session-correction entry point. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class TaskEditorLifecycleTest {

    private static final LocalDate DATE = LocalDate.of(2026, 5, 20);
    private static final int BOOT_COUNT = 7;

    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private TaskEntity task;
    private Context themed;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        themed = new ContextThemeWrapper(context, R.style.Theme_DailyFlow);
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        // The repository's injectable constructor is package-private; keep this UI test
        // in its planned package and reach the seam reflectively.
        Constructor<TaskLifecycleRepository> constructor =
                TaskLifecycleRepository.class.getDeclaredConstructor(
                        Context.class, AppDatabase.class, BootCountProvider.class);
        constructor.setAccessible(true);
        repository = constructor.newInstance(context, db,
                (BootCountProvider) () -> BOOT_COUNT);
        long categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        task = new TaskEntity();
        task.categoryId = categoryId;
        task.title = "Draft the outline";
        task.taskType = TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = "NONE";
        task.startDate = DATE.toString();
        task.status = TaskEntity.STATUS_TODO;
        task.createdAt = "2026-05-01T08:00:00";
        task.id = db.taskDao().insert(task);
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void editorShowsMoreOptionsAndTrackingHistory() {
        View view = LayoutInflater.from(themed)
                .inflate(R.layout.activity_task_editor, null);

        assertNotNull(view.findViewById(R.id.input_estimated_minutes));
        assertNotNull(view.findViewById(R.id.input_project));
        assertNotNull(view.findViewById(R.id.input_next_action));
        assertNotNull(view.findViewById(R.id.card_tracking_history));
        assertNotNull(view.findViewById(R.id.status_action_row));
        assertNotNull(view.findViewById(R.id.sessions_container));
    }

    @Test
    public void closedSessionRowShowsDurationAndCorrectAction() {
        TaskTimeSessionEntity session = TaskTimeSessionEntity.closed(
                task.id, DATE.toString(), 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, BOOT_COUNT);
        boolean[] corrected = {false};
        View row = sessionRow();

        TaskEditorActivity.bindSessionRow(row, session, 120_000L, () -> corrected[0] = true);

        assertEquals("1m", text(row, R.id.session_duration));
        assertEquals("Tracked", text(row, R.id.session_state));
        MaterialButton correct = row.findViewById(R.id.btn_correct_session);
        assertEquals(View.VISIBLE, correct.getVisibility());
        correct.performClick();
        assertTrue(corrected[0]);
    }

    @Test
    public void interruptedSessionIsCorrectableAndRunningSessionIsNot() {
        TaskTimeSessionEntity interrupted = TaskTimeSessionEntity.running(
                task.id, DATE.toString(), 1_000L, BOOT_COUNT);
        interrupted.state = TaskTimeSessionEntity.STATE_INTERRUPTED;
        interrupted.activeSlot = null;
        View interruptedRow = sessionRow();
        TaskEditorActivity.bindSessionRow(interruptedRow, interrupted, 120_000L, () -> { });

        assertEquals("0m", text(interruptedRow, R.id.session_duration));
        assertEquals("Interrupted", text(interruptedRow, R.id.session_state));
        assertEquals(View.VISIBLE,
                interruptedRow.findViewById(R.id.btn_correct_session).getVisibility());

        TaskTimeSessionEntity running = TaskTimeSessionEntity.running(
                task.id, DATE.toString(), 1_000L, BOOT_COUNT);
        View runningRow = sessionRow();
        TaskEditorActivity.bindSessionRow(runningRow, running, 120_000L, () -> { });

        assertEquals("Running", text(runningRow, R.id.session_state));
        assertEquals(View.GONE,
                runningRow.findViewById(R.id.btn_correct_session).getVisibility());
    }

    @Test
    public void replacedSessionCannotBeCorrectedTwice() {
        TaskTimeSessionEntity corrected = TaskTimeSessionEntity.closed(
                task.id, DATE.toString(), 1_000L, 61_000L,
                TaskTimeSessionEntity.SOURCE_AUTO, BOOT_COUNT);
        corrected.state = TaskTimeSessionEntity.STATE_CORRECTED;
        corrected.supersededBySessionId = 99L;
        View row = sessionRow();

        TaskEditorActivity.bindSessionRow(row, corrected, 120_000L, () -> { });

        assertEquals("Corrected", text(row, R.id.session_state));
        assertEquals(View.GONE, row.findViewById(R.id.btn_correct_session).getVisibility());
    }

    @Test
    public void nextActionSurvivesPauseAndResume() throws Exception {
        assertTrue(await(cb -> repository.startTask(
                task.id, DATE, false, cb)).isSuccess());
        assertTrue(await(cb -> repository.pauseTask(
                task.id, DATE, "BREAK", "", cb)).isSuccess());
        assertTrue(await(cb -> repository.setNextAction(
                task.id, DATE, "Write the outline", cb)).isSuccess());
        assertTrue(await(cb -> repository.resumeTask(task.id, DATE, cb)).isSuccess());

        assertEquals("Write the outline", db.completionDao()
                .getForDateSync(task.id, DATE.toString()).nextAction);
    }

    private View sessionRow() {
        return LayoutInflater.from(themed)
                .inflate(R.layout.item_task_session, null, false);
    }

    private static String text(View row, int id) {
        return ((TextView) row.findViewById(id)).getText().toString();
    }

    private LifecycleResult await(Consumer<Callback<LifecycleResult>> command)
            throws Exception {
        CompletableFuture<LifecycleResult> future = new CompletableFuture<>();
        command.accept(new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult result) {
                future.complete(result);
            }

            @Override
            public void onError(String message) {
                future.completeExceptionally(new AssertionError(message));
            }
        });
        long deadline = System.currentTimeMillis() + 5_000L;
        while (!future.isDone() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(10L);
        }
        assertTrue("lifecycle callback timed out", future.isDone());
        return future.get(1, TimeUnit.SECONDS);
    }
}

package com.dailyflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.entity.TaskPostponementEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.model.OverdueReviewCandidate;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.List;

/**
 * Task 13 overdue review. One unique decision per occurrence, applied once, with the
 * reschedule/cancel/priority side effects committed in the same transaction.
 */
@RunWith(RobolectricTestRunner.class)
public class OverdueReviewTest {

    private static final int BOOT_COUNT = 9;

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase db;
    private TaskLifecycleRepository repository;
    private long categoryId;
    private LocalDate yesterday;
    private TaskEntity task;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        repository = new TaskLifecycleRepository(context, db, () -> BOOT_COUNT);
        categoryId = db.categoryDao().insert(
                new CategoryEntity("Work", "#258B55", "work", "2026-05-01T08:00:00"));
        yesterday = LocalDate.now().minusDays(1);
        task = insertTask("Overdue task", yesterday);
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void sameOccurrenceIsReviewedOnlyOnce() {
        assertNotNull(repository.firstUnreviewedOverdue());

        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "NO_TIME",
                "busy day", TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE).isSuccess());

        assertNull(repository.firstUnreviewedOverdue());
        assertEquals(1, db.taskOverdueReviewDao().getAllSync().size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
    }

    @Test
    public void reviewPersistsReasonExplanationAndPromptedAt() {
        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "TOO_BIG",
                "split this into two steps",
                TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE).isSuccess());

        TaskOverdueReviewEntity review = db.taskOverdueReviewDao()
                .getForOccurrenceSync(task.id, yesterday.toString());
        assertNotNull(review);
        assertEquals("TOO_BIG", review.reasonCode);
        assertEquals("split this into two steps", review.explanation);
        assertEquals(TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE, review.action);
        assertFalse(review.promptedAt.isEmpty());
        assertFalse(review.decidedAt.isEmpty());
        assertFalse(completion(yesterday).overduePromptedAt.isEmpty());

        TaskActivityEventEntity event = eventOfType(
                task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED);
        assertNotNull(event);
        assertEquals("KEEP_OVERDUE", event.reasonCode);
        assertEquals("split this into two steps", event.reasonText);
        assertEquals(yesterday.toString(), event.occurrenceDate);
    }

    @Test
    public void repeatedReviewIsIdempotentAndNeverReappliesAction() {
        repository.reviewOverdueSync(task.id, yesterday, "NO_TIME", "",
                TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE);

        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "OTHER",
                "second decision", TaskOverdueReviewEntity.ACTION_CANCEL).isSuccess());

        TaskOverdueReviewEntity review = db.taskOverdueReviewDao()
                .getForOccurrenceSync(task.id, yesterday.toString());
        assertEquals(TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE, review.action);
        assertEquals(TaskEntity.STATUS_TODO, completion(yesterday).status);
        assertEquals(TaskEntity.STATUS_TODO, db.taskDao().getByIdSync(task.id).status);
        assertEquals(1, db.taskOverdueReviewDao().getAllSync().size());
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
        assertEquals(0, countEvents(task.id, TaskActivityEventEntity.TYPE_CANCELLED));
    }

    @Test
    public void cancelActionCancelsOccurrenceAndClosesActiveSession() {
        assertTrue(repository.startTaskSync(task.id, yesterday, false).isSuccess());
        TaskTimeSessionEntity active = db.taskTimeSessionDao().getActiveSync();
        assertNotNull(active);

        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "NO_TIME",
                "letting this go", TaskOverdueReviewEntity.ACTION_CANCEL).isSuccess());

        assertEquals(TaskEntity.STATUS_CANCELLED, completion(yesterday).status);
        assertEquals(TaskEntity.STATUS_CANCELLED,
                db.taskDao().getByIdSync(task.id).status);
        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED,
                db.taskTimeSessionDao().getByIdSync(active.id).state);
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_CANCELLED));
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
    }

    @Test
    public void reschedulePreservesOriginalDueDateAndRecordsDeadlineChange() {
        LocalDate target = LocalDate.now().plusDays(2);
        task.dueDate = yesterday.toString();
        db.taskDao().update(task);

        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "NO_TIME",
                "move it", TaskOverdueReviewEntity.ACTION_RESCHEDULE, target, null)
                .isSuccess());

        TaskEntity stored = db.taskDao().getByIdSync(task.id);
        assertEquals(target.toString(), stored.startDate);
        assertEquals(target.toString(), stored.dueDate);
        assertEquals(yesterday.toString(), stored.originalDueDate);
        assertEquals(TaskEntity.STATUS_TODO, stored.status);
        assertEquals(TaskEntity.STATUS_SKIPPED, completion(yesterday).status);

        List<TaskPostponementEntity> postponements =
                db.taskPostponementDao().getForTaskSync(task.id);
        assertEquals(1, postponements.size());
        assertEquals(TaskPostponementEntity.KIND_DEADLINE, postponements.get(0).kind);
        assertEquals(yesterday.toString(), postponements.get(0).fromAt);
        assertEquals(target.toString(), postponements.get(0).toAt);
        assertEquals(1, countEvents(task.id,
                TaskActivityEventEntity.TYPE_DEADLINE_CHANGED));
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
    }

    @Test
    public void rescheduleStopsAnActiveSessionAndResetsStatus() {
        LocalDate target = LocalDate.now().plusDays(1);
        assertTrue(repository.startTaskSync(task.id, yesterday, false).isSuccess());
        TaskTimeSessionEntity active = db.taskTimeSessionDao().getActiveSync();
        assertNotNull(active);

        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "NO_TIME", "",
                TaskOverdueReviewEntity.ACTION_RESCHEDULE, target, null).isSuccess());

        assertNull(db.taskTimeSessionDao().getActiveSync());
        assertEquals(TaskTimeSessionEntity.STATE_CLOSED,
                db.taskTimeSessionDao().getByIdSync(active.id).state);
        assertEquals(TaskEntity.STATUS_TODO,
                db.taskDao().getByIdSync(task.id).status);
        assertEquals(target.toString(), db.taskDao().getByIdSync(task.id).startDate);
    }

    @Test
    public void changePriorityUpdatesTaskAndKeepsTheReviewEvent() {
        assertTrue(repository.reviewOverdueSync(task.id, yesterday, "PRIORITIES_CHANGED",
                "", TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY, null,
                TaskEntity.PRIORITY_HIGH).isSuccess());

        assertEquals(TaskEntity.PRIORITY_HIGH,
                db.taskDao().getByIdSync(task.id).priority);
        assertEquals(1, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
        assertEquals(0, countEvents(task.id, TaskActivityEventEntity.TYPE_CANCELLED));
    }

    @Test
    public void invalidRescheduleAndPriorityAreRejectedBeforeWriting() {
        LifecycleResult missingDate = repository.reviewOverdueSync(task.id, yesterday,
                "NO_TIME", "", TaskOverdueReviewEntity.ACTION_RESCHEDULE);
        assertEquals(LifecycleResult.OUTCOME_INVALID, missingDate.outcome);
        assertEquals("invalid-reschedule-date", missingDate.message);

        LifecycleResult missingPriority = repository.reviewOverdueSync(task.id, yesterday,
                "NO_TIME", "", TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY, null, null);
        assertEquals(LifecycleResult.OUTCOME_INVALID, missingPriority.outcome);
        assertEquals("invalid-priority", missingPriority.message);

        LifecycleResult pastDate = repository.reviewOverdueSync(task.id, yesterday,
                "NO_TIME", "", TaskOverdueReviewEntity.ACTION_RESCHEDULE, yesterday, null);
        assertEquals(LifecycleResult.OUTCOME_INVALID, pastDate.outcome);

        assertNull(db.taskOverdueReviewDao().getForOccurrenceSync(
                task.id, yesterday.toString()));
        assertEquals(0, db.taskOverdueReviewDao().getAllSync().size());
        assertEquals(0, countEvents(task.id, TaskActivityEventEntity.TYPE_OVERDUE_REVIEWED));
    }

    @Test
    public void firstUnreviewedOverduePicksTheOldestOccurrence() {
        LocalDate older = LocalDate.now().minusDays(3);
        TaskEntity olderTask = insertTask("Older task", older);

        OverdueReviewCandidate candidate = repository.firstUnreviewedOverdue();
        assertNotNull(candidate);
        assertEquals(olderTask.id, candidate.taskId);
        assertEquals(older, candidate.occurrenceDate);
        assertEquals(3L, candidate.daysOverdue);

        repository.reviewOverdueSync(olderTask.id, older, "FORGOT", "",
                TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE);

        OverdueReviewCandidate next = repository.firstUnreviewedOverdue();
        assertNotNull(next);
        assertEquals(task.id, next.taskId);
        assertEquals(yesterday, next.occurrenceDate);
    }

    @Test
    public void completedOccurrenceIsNeverOfferedForReview() {
        assertTrue(repository.completeTaskSync(task.id, yesterday, "").isSuccess());
        assertEquals(TaskEntity.STATUS_DONE, completion(yesterday).status);

        assertNull(repository.firstUnreviewedOverdue());
    }

    private TaskEntity insertTask(String title, LocalDate start) {
        TaskEntity entity = new TaskEntity();
        entity.categoryId = categoryId;
        entity.title = title;
        entity.taskType = TaskEntity.TYPE_ONE_TIME;
        entity.repeatRule = "NONE";
        entity.startDate = start.toString();
        entity.dueDate = start.toString();
        entity.status = TaskEntity.STATUS_TODO;
        entity.createdAt = "2026-05-01T08:00:00";
        entity.id = db.taskDao().insert(entity);
        return entity;
    }

    private TaskCompletionEntity completion(LocalDate date) {
        return db.completionDao().getForDateSync(task.id, date.toString());
    }

    private int countEvents(long taskId, String type) {
        int count = 0;
        for (TaskActivityEventEntity event : db.taskActivityEventDao()
                .getForTaskSync(taskId)) {
            if (type.equals(event.type)) {
                count++;
            }
        }
        return count;
    }

    private TaskActivityEventEntity eventOfType(long taskId, String type) {
        for (TaskActivityEventEntity event : db.taskActivityEventDao()
                .getForTaskSync(taskId)) {
            if (type.equals(event.type)) {
                return event;
            }
        }
        return null;
    }
}

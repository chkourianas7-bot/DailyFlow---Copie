# Task Lifecycle, Time Tracking and Review Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a complete task execution loop — lifecycle states, automatic time sessions, status-aware notification actions, next actions, timeline, overdue review, time reports and an optional daily review — without breaking existing tasks, habits, alarms, reading data or backups.

**Architecture:** Occurrence-first Room v5 model. One-time and recurring tasks keep per-occurrence state in `task_completions`; `TaskLifecycleRepository` is the single write path for lifecycle, sessions, notes, postponements and reviews. Pure engines own transition, duration, report and review calculations so they can be tested without Android.

**Tech Stack:** Java 17, XML, AndroidX, Room 2.6.1, WorkManager 2.9.0, Material Components 1.12.0, JUnit 4, Robolectric, AndroidX Test.

**Spec:** `docs/DESIGN_TASK_LIFECYCLE.md`

## Global Constraints

- Java source/target 17; `minSdk 26`; `compileSdk 34`; `targetSdk 34`.
- Do not add dependencies.
- Do not use destructive migrations or drop user data.
- `TaskEntity.STATUS_DONE` remains the stored value for Completed.
- `SKIPPED` remains a distinct occurrence status; `pausedUntil` keeps its habit meaning.
- One active timer globally, enforced by a unique index on `task_time_sessions.activeSlot`.
- Closed sessions are never deleted or overwritten; corrections supersede.
- `INTERRUPTED` sessions contribute zero seconds until corrected.
- Start, Resume, Pause and Complete act immediately from cards and notifications.
- Reasons, notes, next actions and daily reviews are optional.
- Do Later never changes the original deadline.
- Dismissing a reminder is not cancelling a task.
- Existing alarm, WorkManager, reading-tracker and backup behaviour must keep working.
- New UI text must exist in `values/strings.xml` and `values-ar/strings.xml`.
- No git repository is present. Each task ends with a build/test checkpoint instead of a commit.

## Build Commands

```powershell
$env:JAVA_HOME="C:\Users\Anas\AppData\Local\Temp\opencode\df-tools\jdk\jdk-17.0.21.1+2"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat assembleDebugAndroidTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleRelease
```

## Review Focus

These are the five inputs most likely to break a real user, and each is pinned to a task test:

1. **Duplicate notification action** — two Complete/Start broadcasts arrive close together. Expected: one session, one event, no crash. Tested in Task 10.
2. **Reboot during an active session** — the timer must stop being counted, remain reviewable and never inflate totals. Tested in Task 6.
3. **Action on an overdue recurring occurrence** — Start/Complete on yesterday must use `displayDate`, not today. Tested in Task 5.
4. **Do Later across reboot/time change** — the one-off reminder must be re-enqueued, not lost or duplicated. Tested in Task 11.
5. **Clock change or manual correction** — negative durations must clamp, and the original session must remain. Tested in Task 3 and Task 12.

## File Structure

### New data layer

| File | Responsibility |
| --- | --- |
| `data/entity/TaskTimeSessionEntity.java` | Session rows, active-slot invariant, correction links |
| `data/entity/TaskActivityEventEntity.java` | Immutable activity timeline rows |
| `data/entity/TaskNoteEntity.java` | Typed notes |
| `data/entity/TaskPostponementEntity.java` | Do Later / reschedule history |
| `data/entity/TaskReminderEntity.java` | Reminder delivery audit and one-off reminders |
| `data/entity/TaskOverdueReviewEntity.java` | One review row per task occurrence |
| `data/entity/DailyReviewEntity.java` | One saved review per date |
| `data/dao/TaskTimeSessionDao.java` | Session queries and active-session lookup |
| `data/dao/TaskActivityEventDao.java` | Timeline insert/query |
| `data/dao/TaskNoteDao.java` | Note insert/query |
| `data/dao/TaskPostponementDao.java` | Postponement insert/query |
| `data/dao/TaskReminderDao.java` | Pending reminder re-enqueue and status updates |
| `data/dao/TaskOverdueReviewDao.java` | Unique review lookup |
| `data/dao/DailyReviewDao.java` | Review upsert/query |
| `data/repository/TaskLifecycleRepository.java` | Single write path for lifecycle, sessions, notes, postponements and review |
| `data/repository/TimeTrackingRecovery.java` | Boot-count recovery |

### New pure logic

| File | Responsibility |
| --- | --- |
| `utils/TaskLifecycleRules.java` | Transitions, action sets, terminal/overdue rules |
| `utils/TimeTrackingEngine.java` | Duration, aggregation, hour buckets, interrupted exclusion |
| `utils/TimeReportEngine.java` | Report totals, planned-vs-actual, similar-task averages |
| `utils/DailyReviewEngine.java` | Day counts, tracked totals, distribution |
| `data/model/LifecycleResult.java` | Success/conflict/not-found/invalid result |
| `data/model/ActiveTimer.java` | Active task/session view model |
| `data/model/TimeReport.java` | Report data |
| `data/model/DailyReviewSummary.java` | Review data |
| `data/model/OverdueReviewCandidate.java` | One overdue occurrence |

### Modified files

`data/entity/TaskEntity.java`, `data/entity/TaskCompletionEntity.java`, `data/database/AppDatabase.java`, `data/database/DatabaseMigrations.java`, `data/dao/TaskDao.java`, `data/dao/TaskCompletionDao.java`, `data/repository/TaskRepository.java`, `data/model/TaskWithCategory.java`, `data/model/TaskFilter.java`, `data/model/HomeData.java`, `data/backup/BackupData.java`, `data/backup/BackupCodec.java`, `reminders/ReminderScheduler.java`, `reminders/ReminderWorker.java`, `reminders/NotificationHelper.java`, `reminders/AlarmActionReceiver.java`, `reminders/BootReceiver.java`, `DailyFlowApp.java`, `AndroidManifest.xml`, `ui/...`, layouts, strings.

---

## Task 1: Room v5 entities, DAOs, database and migration

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/data/entity/TaskEntity.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/entity/TaskCompletionEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskTimeSessionEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskActivityEventEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskNoteEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskPostponementEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskReminderEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/TaskOverdueReviewEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/entity/DailyReviewEntity.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskTimeSessionDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskActivityEventDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskNoteDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskPostponementDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskReminderDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/TaskOverdueReviewDao.java`
- Create: `app/src/main/java/com/dailyflow/app/data/dao/DailyReviewDao.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/database/AppDatabase.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/database/DatabaseMigrations.java`
- Test: `app/src/androidTest/java/com/dailyflow/app/data/database/DatabaseMigrationTest.java`
- Test: `app/src/androidTest/java/com/dailyflow/app/data/AppDatabaseTest.java`

**Interfaces:**
- Consumes: current `TaskEntity`, `TaskCompletionEntity`, `AppDatabase`.
- Produces:
  - `TaskEntity` fields: `int estimatedMinutes`, `String project`, `String originalDueDate`.
  - `TaskCompletionEntity` fields: `String startedAt`, `String pausedAt`, `String cancelledAt`, `String reopenedAt`, `String overduePromptedAt`, `int estimatedMinutes`, `String nextAction`.
  - `TaskTimeSessionDao.getActiveSync()`, `observeActive()`, `getRunningSync()`, `getByIdSync(long)`, `getActiveForTaskSync(long, String)`, `getForOccurrenceSync(long, String)`, `insert`, `update`, `close`.
  - `TaskActivityEventDao.countForTask(long)`, `TaskPostponementDao.countForTask(long)`, `TaskReminderDao.countScheduledForTask(long)`, `TaskOverdueReviewDao.getForOccurrenceSync(long, String)`.
  - `DatabaseMigrations.MIGRATION_4_5`.
  - `AppDatabase` version 5 with all new DAOs.

- [ ] **Step 1: Write the failing migration and schema tests**

Add cases to `DatabaseMigrationTest`:

```java
@Test
public void migration4To5KeepsDataAndBackfillsOriginalDueDate() throws Exception {
    String db = "migration-4-5-test.db";
    SupportSQLiteDatabase database = helper.createDatabase(db, 4);
    database.execSQL("INSERT INTO categories (id, name, color, icon, createdAt) "
            + "VALUES (1, 'Home', '#258B55', 'home', '2026-01-01T08:00:00')");
    database.execSQL("INSERT INTO tasks (id, categoryId, title, description, taskType, "
            + "status, repeatRule, reminderEnabled, reminderTime, reminderType, alarmSound, "
            + "notificationSound, startDate, dueDate, priority, pausedUntil, readingBookId, "
            + "isFavorite, isArchived, createdAt) VALUES "
            + "(1, 1, 'Keep me', '', 'ONE_TIME', 'SKIPPED', 'NONE', 0, NULL, 'NONE', '', "
            + "'', '2026-01-01', '2026-01-05', 'NORMAL', NULL, 0, 0, 0, "
            + "'2026-01-01T08:00:00')");
    database.close();

    SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(
            db, 5, true, DatabaseMigrations.MIGRATION_4_5);

    assertEquals(1, count(migrated, "SELECT COUNT(*) FROM tasks"));
    assertEquals("SKIPPED", string(migrated, "SELECT status FROM tasks WHERE id = 1"));
    assertEquals("2026-01-05", string(migrated,
            "SELECT originalDueDate FROM tasks WHERE id = 1"));
    assertEquals(0, count(migrated,
            "SELECT estimatedMinutes FROM tasks WHERE id = 1"));
}
```

Add to `AppDatabaseTest`:

```java
@Test
public void onlyOneActiveSessionIsAllowed() {
    CategoryEntity category = insertCategory("Home");
    TaskEntity task = insertTask(category.id, "Focus");

    TaskTimeSessionEntity first = TaskTimeSessionEntity.running(
            task.id, "2026-05-20", 1_000L, 1);
    TaskTimeSessionEntity second = TaskTimeSessionEntity.running(
            task.id, "2026-05-20", 2_000L, 1);

    database.taskTimeSessionDao().insert(first);
    assertThrows(SQLiteConstraintException.class,
            () -> database.taskTimeSessionDao().insert(second));
    assertEquals(1, database.taskTimeSessionDao().getRunningSync().size());
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat assembleDebugAndroidTest`
Expected: compile failure because `MIGRATION_4_5`, new entities and DAOs do not exist.

- [ ] **Step 3: Add fields and entities**

Use the exact columns from the design. `TaskTimeSessionEntity` must expose factory helpers:

```java
public static TaskTimeSessionEntity running(long taskId, String occurrenceDate,
                                             long startedAtEpochMillis, int bootCount)
public static TaskTimeSessionEntity closed(long taskId, String occurrenceDate,
                                            long startedAtEpochMillis, long endedAtEpochMillis,
                                            String source, int bootCount)
```

`TaskTimeSessionEntity` constants:

```java
public static final String STATE_RUNNING = "RUNNING";
public static final String STATE_CLOSED = "CLOSED";
public static final String STATE_CORRECTED = "CORRECTED";
public static final String STATE_INTERRUPTED = "INTERRUPTED";
public static final String SOURCE_AUTO = "AUTO";
public static final String SOURCE_MANUAL = "MANUAL";
public static final String SOURCE_CORRECTION = "CORRECTION";
public static final Integer ACTIVE_SLOT = 1;
```

`TaskCompletionEntity` constants and status validation must accept `PAUSED` and `CANCELLED`.

- [ ] **Step 4: Add DAOs**

Add the queries and inserts needed by later tasks. At minimum:

```java
@Query("SELECT * FROM task_time_sessions WHERE activeSlot = 1 LIMIT 1")
TaskTimeSessionEntity getActiveSync();

@Query("SELECT * FROM task_time_sessions WHERE activeSlot = 1 LIMIT 1")
LiveData<TaskTimeSessionEntity> observeActive();

@Query("SELECT * FROM task_time_sessions WHERE state = 'RUNNING'")
List<TaskTimeSessionEntity> getRunningSync();

@Query("SELECT * FROM task_time_sessions WHERE id = :id LIMIT 1")
TaskTimeSessionEntity getByIdSync(long id);

@Query("SELECT * FROM task_time_sessions WHERE taskId = :taskId "
        + "AND occurrenceDate = :occurrenceDate AND activeSlot = 1 LIMIT 1")
TaskTimeSessionEntity getActiveForTaskSync(long taskId, String occurrenceDate);

@Query("UPDATE task_time_sessions SET state = :state, activeSlot = NULL, "
        + "endedAtEpochMillis = :endedAt, durationSeconds = :durationSeconds "
        + "WHERE id = :id AND endedAtEpochMillis = 0")
int close(long id, String state, long endedAt, long durationSeconds);
```

- [ ] **Step 5: Register entities and bump the database**

`AppDatabase` becomes version 5 and exposes the new DAOs. `DatabaseMigrations.MIGRATION_4_5` uses the DDL from the design. Add it to `ALL`.

- [ ] **Step 6: Run tests to verify they pass**

Run: `.\gradlew.bat assembleDebugAndroidTest`
Expected: compile succeeds and migration tests are available.

Run on a device or emulator when available:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Expected: migration and active-slot tests pass.

- [ ] **Step 7: Checkpoint**

Run `.\gradlew.bat testDebugUnitTest` and `.\gradlew.bat assembleDebug`. Record the result. No git commit exists.

---

## Task 2: Pure lifecycle rules

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/utils/TaskLifecycleRules.java`
- Test: `app/src/test/java/com/dailyflow/app/utils/TaskLifecycleRulesTest.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/model/TaskFilter.java`
- Modify: `app/src/main/java/com/dailyflow/app/utils/ProgressCalculator.java`
- Test: `app/src/test/java/com/dailyflow/app/utils/ProgressCalculatorTest.java`

**Interfaces:**
- Consumes: `TaskEntity` status constants.
- Produces:
  - `TaskLifecycleRules.canTransition(String from, String action)`
  - `TaskLifecycleRules.actionsFor(String status)`
  - `TaskLifecycleRules.isTerminal(String status)`
  - `TaskLifecycleRules.isOverdue(TaskEntity task, String status, LocalDate occurrenceDate, LocalDate today)`
  - Action constants `ACTION_START`, `ACTION_PAUSE`, `ACTION_RESUME`, `ACTION_COMPLETE`, `ACTION_CANCEL`, `ACTION_REOPEN`, `ACTION_SKIP`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void pausedCanResumeAndCompleteButNotStart() {
    assertTrue(TaskLifecycleRules.canTransition(
            TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_RESUME));
    assertTrue(TaskLifecycleRules.canTransition(
            TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_COMPLETE));
    assertFalse(TaskLifecycleRules.canTransition(
            TaskEntity.STATUS_PAUSED, TaskLifecycleRules.ACTION_START));
}

@Test
public void cancelledAndSkippedAreNotOverdue() {
    TaskEntity task = new TaskEntity();
    task.startDate = "2026-05-01";
    task.dueDate = "2026-05-20";
    assertFalse(TaskLifecycleRules.isOverdue(task, TaskEntity.STATUS_CANCELLED,
            LocalDate.of(2026, 5, 20), LocalDate.of(2026, 5, 21)));
    assertFalse(TaskLifecycleRules.isOverdue(task, TaskEntity.STATUS_SKIPPED,
            LocalDate.of(2026, 5, 20), LocalDate.of(2026, 5, 21)));
}
```

Add `ProgressCalculatorTest` cases for `PAUSED` unfinished and `CANCELLED` excluded.

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.dailyflow.app.utils.TaskLifecycleRulesTest"`
Expected: compile failure for missing class.

- [ ] **Step 3: Implement the rules**

Return immutable action lists; do not include actions that are invalid for the status. Keep `SKIPPED` handled explicitly.

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.dailyflow.app.utils.TaskLifecycleRulesTest" --tests "com.dailyflow.app.utils.ProgressCalculatorTest"`
Expected: PASS.

- [ ] **Step 5: Checkpoint**

Run `.\gradlew.bat testDebugUnitTest`. Record the result.

---

## Task 3: Time tracking engine

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/utils/TimeTrackingEngine.java`
- Test: `app/src/test/java/com/dailyflow/app/utils/TimeTrackingEngineTest.java`

**Interfaces:**
- Consumes: `TaskTimeSessionEntity`.
- Produces:
  - `long durationSeconds(long startMillis, long endMillis)`
  - `long activeElapsedSeconds(long startMillis, long nowMillis)`
  - `long sessionSeconds(TaskTimeSessionEntity session, long nowMillis)`
  - `boolean countsTowardTotals(TaskTimeSessionEntity session)`
  - `String formatDuration(long seconds)`
  - `long totalSeconds(List<TaskTimeSessionEntity> sessions, long nowMillis)`
  - `Map<Long, Long> secondsByTask(List<TaskTimeSessionEntity> sessions, long nowMillis)`
  - `Map<Long, Long> secondsByCategory(...)`
  - `Map<String, Long> secondsByProject(...)`
  - `long[] hourBuckets(List<TaskTimeSessionEntity> sessions, long nowMillis)`

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void interruptedAndCorrectedSessionsContributeZero() {
    TaskTimeSessionEntity interrupted = session(1000L, 2000L,
            TaskTimeSessionEntity.STATE_INTERRUPTED);
    TaskTimeSessionEntity corrected = session(1000L, 2000L,
            TaskTimeSessionEntity.STATE_CORRECTED);
    assertEquals(0L, TimeTrackingEngine.sessionSeconds(interrupted, 10_000L));
    assertEquals(0L, TimeTrackingEngine.sessionSeconds(corrected, 10_000L));
}

@Test
public void negativeDurationClampsToZero() {
    assertEquals(0L, TimeTrackingEngine.durationSeconds(2_000L, 1_000L));
}

@Test
public void runningSessionUsesElapsedTime() {
    assertEquals(90L, TimeTrackingEngine.activeElapsedSeconds(1_000L, 91_000L));
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.dailyflow.app.utils.TimeTrackingEngineTest"`
Expected: compile failure.

- [ ] **Step 3: Implement the engine**

Use `Math.max(0L, (end - start) / 1000L)`. For hour buckets, split each session across clock-hour boundaries and ignore sessions that do not count.

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.dailyflow.app.utils.TimeTrackingEngineTest"`
Expected: PASS.

- [ ] **Step 5: Checkpoint**

Run the full unit suite.

---

## Task 4: Time report and daily review engines

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/data/model/TimeReport.java`
- Create: `app/src/main/java/com/dailyflow/app/data/model/DailyReviewSummary.java`
- Create: `app/src/main/java/com/dailyflow/app/utils/TimeReportEngine.java`
- Create: `app/src/main/java/com/dailyflow/app/utils/DailyReviewEngine.java`
- Test: `app/src/test/java/com/dailyflow/app/utils/TimeReportEngineTest.java`
- Test: `app/src/test/java/com/dailyflow/app/utils/DailyReviewEngineTest.java`

**Interfaces:**
- Consumes: tasks, categories, sessions, completions, postponements.
- Produces:
  - `TimeReport TimeReportEngine.build(...)`
  - `DailyReviewSummary DailyReviewEngine.build(...)`

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void reportExcludesInterruptedTimeAndComparesEstimate() {
    TaskEntity task = task(1L, "Focus", 60);
    TaskTimeSessionEntity interrupted = session(task.id, 1_000L, 3_601_000L,
            TaskTimeSessionEntity.STATE_INTERRUPTED);
    TaskTimeSessionEntity closed = session(task.id, 10_000L, 1_810_000L,
            TaskTimeSessionEntity.STATE_CLOSED);
    TimeReport report = TimeReportEngine.build(
            List.of(task), List.of(), List.of(interrupted, closed),
            List.of(), LocalDate.of(2026, 5, 20), LocalDate.of(2026, 5, 20), 9_999_999L);
    assertEquals(1_800L, report.totalSeconds);
    assertEquals(1_800L, report.plannedVsActual.get(0).actualSeconds);
    assertEquals(60L, report.plannedVsActual.get(0).plannedMinutes);
}
```

Add a daily review test asserting completed/in-progress/postponed counts and tracked seconds.

- [ ] **Step 2: Run tests to verify they fail**

Expected: compile failure for missing classes.

- [ ] **Step 3: Implement the engines**

Keep the models as public final fields for simple UI binding. Use `TimeTrackingEngine` for all duration math. Do not query the database here.

- [ ] **Step 4: Run tests to verify they pass**

Run both test classes. Expected: PASS.

- [ ] **Step 5: Checkpoint**

Run the full unit suite.

---

## Task 5: Lifecycle repository core

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/data/model/LifecycleResult.java`
- Create: `app/src/main/java/com/dailyflow/app/data/model/ActiveTimer.java`
- Create: `app/src/main/java/com/dailyflow/app/data/repository/TaskLifecycleRepository.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/TaskRepository.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/Callback.java` only if a generic harmony issue appears
- Test: `app/src/test/java/com/dailyflow/app/data/repository/TaskLifecycleRepositoryTest.java`

**Interfaces:**
- Consumes: all new DAOs, `TaskLifecycleRules`, `TimeTrackingEngine`, `ReminderScheduler`, `TodayWidgetProvider`.
- Produces:
  - `static TaskLifecycleRepository getInstance(Context)`
  - package-private `TaskLifecycleRepository(Context, AppDatabase, BootCountProvider)` for tests
  - `startTask(long, LocalDate, boolean, Callback<LifecycleResult>)`
  - `pauseTask(long, LocalDate, String, String, Callback<LifecycleResult>)`
  - `resumeTask(long, LocalDate, Callback<LifecycleResult>)`
  - `completeTask(long, LocalDate, String, Callback<LifecycleResult>)`
  - `cancelTask(long, LocalDate, String, String, Callback<LifecycleResult>)`
  - `reopenTask(long, LocalDate, Callback<LifecycleResult>)`
  - `skipTask(long, LocalDate, Callback<LifecycleResult>)`
  - `setNextAction(long, LocalDate, String, Callback<LifecycleResult>)`
  - `addNote(long, LocalDate, String type, String content, Callback<LifecycleResult>)`
  - `doLater(long, LocalDate, LocalDateTime triggerAt, String reasonCode, String reasonText, Callback<LifecycleResult>)`
  - `dismissReminder(long, LocalDate, Callback<LifecycleResult>)`
  - `correctSession(long sessionId, long startMillis, long endMillis, String note, Callback<LifecycleResult>)`
  - `addManualSession(long taskId, LocalDate date, long startMillis, long endMillis, String note, Callback<LifecycleResult>)`
  - `reviewOverdue(long taskId, LocalDate date, String reasonCode, String explanation, String action, Callback<LifecycleResult>)`
  - `OverdueReviewCandidate firstUnreviewedOverdue()`
  - `recoverInterruptedSessions(Callback<Integer>)`
  - `ActiveTimer` fields: `long sessionId`, `long taskId`, `String taskTitle`, `String nextAction`, `long startedAtEpochMillis`, `String occurrenceDate`.

Use:

```java
public LiveData<TaskTimeSessionEntity> observeActiveSession()
public LiveData<List<TaskTimeSessionEntity>> observeSessions(long taskId)
```

- [ ] **Step 1: Write the failing tests**

```java
@RunWith(RobolectricTestRunner.class)
public class TaskLifecycleRepositoryTest {

    @Test
    public void startPauseResumeCompleteKeepsOneSessionAtATime() {
        Fixture f = fixture();
        LifecycleResult start = f.await(cb -> f.repository.startTask(
                f.task.id, LOCAL_DATE, false, cb));
        assertTrue(start.isSuccess());
        assertEquals(1, f.sessionDao.getForOccurrenceSync(
                f.task.id, LOCAL_DATE.toString()).size());

        f.await(cb -> f.repository.pauseTask(
                f.task.id, LOCAL_DATE, "BREAK", "", cb));
        assertNull(f.sessionDao.getActiveSync());
        assertEquals(TaskEntity.STATUS_PAUSED,
                f.completionDao.getForDateSync(f.task.id, LOCAL_DATE.toString()).status);

        f.await(cb -> f.repository.resumeTask(f.task.id, LOCAL_DATE, cb));
        assertEquals(1, f.sessionDao.getActiveSync().activeSlot);

        f.await(cb -> f.repository.completeTask(f.task.id, LOCAL_DATE, "", cb));
        assertNull(f.sessionDao.getActiveSync());
        assertEquals(TaskEntity.STATUS_DONE,
                f.completionDao.getForDateSync(f.task.id, LOCAL_DATE.toString()).status);
        assertEquals(2, f.sessionDao.getForOccurrenceSync(
                f.task.id, LOCAL_DATE.toString()).size());
    }
}
```

Create the fixture with an in-memory `AppDatabase`, one category, one task and a fake `BootCountProvider`. `await(...)` runs the repository callback under `ShadowLooper.runUiThreadTasksIncludingDelayedTasks()` and returns the result.

Add tests for conflict, idempotent duplicate Start/Complete, overdue occurrence date, and next-action persistence.

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "com.dailyflow.app.data.repository.TaskLifecycleRepositoryTest"`
Expected: compile failure.

- [ ] **Step 3: Implement the repository**

Every public method runs on `AppExecutors.diskIO()`. Every mutation uses `database.runInTransaction`. Close sessions with the conditional `close` query so a duplicate action cannot close twice. Insert activity events only when a state actually changes. Delegate `TaskRepository.setStatus`/`toggleDone` to this class.

- [ ] **Step 4: Run tests to verify they pass**

Run the repository test and the existing task/reminder tests.

- [ ] **Step 5: Checkpoint**

Run the full unit suite and `assembleDebug`.

---

## Task 6: Reboot and interrupted-session recovery

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/data/repository/TimeTrackingRecovery.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/TaskLifecycleRepository.java`
- Modify: `app/src/main/java/com/dailyflow/app/DailyFlowApp.java`
- Modify: `app/src/main/java/com/dailyflow/app/reminders/BootReceiver.java`
- Test: `app/src/test/java/com/dailyflow/app/data/repository/TimeTrackingRecoveryTest.java`

**Interfaces:**
- Consumes: `TaskTimeSessionDao`, `TaskCompletionDao`, `BootCountProvider`.
- Produces:
  - `interface BootCountProvider { int currentBootCount(); }`
  - `int TimeTrackingRecovery.recover()` — returns the number of sessions marked interrupted.
  - `TaskLifecycleRepository.recoverInterruptedSessions(Callback<Integer>)`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void rebootMarksRunningSessionInterruptedWithoutCountingTime() {
    FakeBootCount boot = new FakeBootCount(2);
    TaskTimeSessionEntity running = TaskTimeSessionEntity.running(
            task.id, "2026-05-20", 1_000L, 1);
    sessionDao.insert(running);

    int changed = recovery.recover();

    assertEquals(1, changed);
    TaskTimeSessionEntity stored = sessionDao.getByIdSync(running.id);
    assertEquals(TaskTimeSessionEntity.STATE_INTERRUPTED, stored.state);
    assertNull(stored.activeSlot);
    assertEquals(0L, TimeTrackingEngine.sessionSeconds(stored, 10_000L));
}
```

Add a same-boot test asserting the session stays `RUNNING`.

- [ ] **Step 2: Run tests to verify they fail**

Expected: compile failure.

- [ ] **Step 3: Implement recovery**

Production uses `Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)`. Mark only `RUNNING` rows with a different boot count. Never change `startedAtEpochMillis`. Close rows whose occurrence is terminal.

- [ ] **Step 4: Run tests to verify they pass**

Run the recovery test. Expected: PASS.

- [ ] **Step 5: Checkpoint**

Run the full unit suite.

---

## Task 7: Task card status and primary action

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/utils/UiUtils.java`
- Modify: `app/src/main/java/com/dailyflow/app/ui/adapters/TaskAdapter.java`
- Modify: `app/src/main/java/com/dailyflow/app/ui/adapters/HomeTaskAdapter.java`
- Modify: `app/src/main/res/layout/item_task.xml`
- Modify: `app/src/main/java/com/dailyflow/app/ui/common/TaskActions.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/TaskViewModel.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/HomeViewModel.java`
- Test: `app/src/test/java/com/dailyflow/app/ui/adapters/TaskAdapterLifecycleTest.java`

**Interfaces:**
- Consumes: `TaskLifecycleRepository`, `LifecycleResult`, `UiUtils`.
- Produces:
  - `UiUtils.statusLabel/statusColor/statusContainerColor` for PAUSED and CANCELLED.
  - `TaskAdapter.Listener.onPrimaryAction(TaskWithCategory)`.
  - `TaskAdapter.Listener.onAddNote(TaskWithCategory)`.
  - `TaskAdapter.Listener.onShowTimeline(TaskWithCategory)`.

- [ ] **Step 1: Write the failing binding test**

```java
@Test
public void pausedTaskShowsResumeAction() {
    TaskWithCategory item = item(TaskEntity.STATUS_PAUSED);
    TaskAdapter adapter = new TaskAdapter(listener);
    adapter.submit(List.of(item));
    ViewHolder holder = adapter.onCreateViewHolder(parent, 0);
    adapter.onBindViewHolder(holder, 0);
    assertEquals("Resume", button(holder.itemView, R.id.task_primary_action).getText());
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing primary action view or listener method.

- [ ] **Step 3: Implement**

Add a `MaterialButton`/`TextView` primary action. It shows Start for TODO, Pause for IN_PROGRESS, Resume for PAUSED, Reopen for DONE/CANCELLED/SKIPPED. Keep the existing status icon but do not use it as the only action. Add muted styling for CANCELLED and SKIPPED.

- [ ] **Step 4: Run tests to verify they pass**

Run `TaskAdapterLifecycleTest` and `TaskAdapterLongPressTest`.

- [ ] **Step 5: Checkpoint**

`assembleDebug` must pass.

---

## Task 8: Task detail, next action and tracking history

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/ui/tasks/TaskEditorActivity.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/TaskEditorViewModel.java`
- Modify: `app/src/main/res/layout/activity_task_editor.xml`
- Create: `app/src/main/res/layout/item_task_session.xml`
- Test: `app/src/test/java/com/dailyflow/app/ui/tasks/TaskEditorLifecycleTest.java`

**Interfaces:**
- Consumes: lifecycle repository, session LiveData.
- Produces:
  - next-action input and save path
  - estimated duration and project inputs
  - status action row
  - session list with Correct action

- [ ] **Step 1: Write the failing test**

```java
@Test
public void nextActionSurvivesPauseAndResume() {
    repository.startTask(task.id, date, false, cb);
    repository.pauseTask(task.id, date, "BREAK", "", cb);
    repository.setNextAction(task.id, date, "Write the outline", cb);
    repository.resumeTask(task.id, date, cb);

    assertEquals("Write the outline", completionDao
            .getForDateSync(task.id, date.toString()).nextAction);
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: setNextAction not implemented or next-action field missing from the editor binding.

- [ ] **Step 3: Implement**

Add the fields under "More options" and a "Tracking & history" card. Load next action for the displayed occurrence. Show estimated vs tracked and session rows. A session row's "Correct" opens time pickers.

- [ ] **Step 4: Run tests and compile**

Run the test and `assembleDebug`.

- [ ] **Step 5: Checkpoint**

Record the result.

---

## Task 9: Home active timer and conflict dialog

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/ui/home/HomeFragment.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/HomeViewModel.java`
- Modify: `app/src/main/res/layout/fragment_home.xml`
- Create: `app/src/main/res/layout/card_active_task.xml`
- Test: `app/src/test/java/com/dailyflow/app/ui/home/HomeActiveTimerTest.java`

**Interfaces:**
- Consumes: `observeActiveSession`, `ActiveTimer`, lifecycle actions.
- Produces: active card with `Chronometer`, task title, next action, Start/Pause/Resume/Complete.

- [ ] **Step 1: Write the failing test**

```java
@Test
public void activeSessionBindsNextActionAndChronometer() {
    ActiveTimer timer = new ActiveTimer(1L, 1L, "Draft", "Write intro",
            1_000L, "2026-05-20");
    holder.bind(timer);
    assertEquals("Draft", title.getText());
    assertEquals("Write intro", nextAction.getText());
    assertTrue(chronometer.getBase() > 0L);
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing `ActiveTimer` binding.

- [ ] **Step 3: Implement**

Use `Chronometer` with `setBase(SystemClock.elapsedRealtime() - elapsedMillis)`. Starting another task shows the conflict dialog only when the repository returns `CONFLICT`. The dialog's positive action calls `startTask(..., true, ...)`.

- [ ] **Step 4: Run tests and compile**

Run the test and `assembleDebug`.

- [ ] **Step 5: Checkpoint**

Record the result.

---

## Task 10: Direct status-aware notification actions

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/reminders/NotificationHelper.java`
- Modify: `app/src/main/java/com/dailyflow/app/reminders/ReminderWorker.java`
- Modify: `app/src/main/java/com/dailyflow/app/reminders/AlarmActionReceiver.java`
- Create: `app/src/main/java/com/dailyflow/app/reminders/TaskNotificationActionReceiver.java`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/dailyflow/app/reminders/TaskNotificationActionReceiverTest.java`

**Interfaces:**
- Consumes: lifecycle repository.
- Produces:
  - `TaskNotificationActionReceiver.ACTION_START`, `ACTION_RESUME`, `ACTION_PAUSE`, `ACTION_COMPLETE`
  - `EXTRA_TASK_ID`, `EXTRA_DATE`
  - `NotificationHelper.showTaskReminder` chooses actions by status.

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void pauseActionStopsTimerWithoutReason() {
    receiver.onReceive(context, intent(TaskNotificationActionReceiver.ACTION_PAUSE));
    ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    assertNull(sessionDao.getActiveSync());
    assertEquals(TaskEntity.STATUS_PAUSED,
            completionDao.getForDateSync(task.id, date.toString()).status);
}

@Test
public void duplicateCompleteCreatesOneEventAndNoSecondSessionClose() {
    sendComplete();
    sendComplete();
    ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    assertEquals(1, eventDao.countForTask(task.id));
}
```

- [ ] **Step 2: Run tests to verify they fail**

Expected: receiver missing.

- [ ] **Step 3: Implement**

Direct Start/Resume/Pause/Complete. Use `goAsync()` and finish in the callback. Cancel the notification on success. Route alarm Done through `completeTask`. Do not open a sheet for Pause or Complete.

- [ ] **Step 4: Run tests to verify they pass**

Run the receiver test and existing reminder tests.

- [ ] **Step 5: Checkpoint**

Run `assembleDebug` and `testDebugUnitTest`.

---

## Task 11: Do Later and Stop flows

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/ui/reminders/DoLaterBottomSheet.java`
- Create: `app/src/main/java/com/dailyflow/app/ui/reminders/StopReminderBottomSheet.java`
- Create: `app/src/main/java/com/dailyflow/app/ui/reminders/TaskQuickActionActivity.java`
- Create: `app/src/main/res/layout/bottom_sheet_do_later.xml`
- Create: `app/src/main/res/layout/bottom_sheet_stop_reminder.xml`
- Modify: `app/src/main/java/com/dailyflow/app/reminders/NotificationHelper.java`
- Modify: `app/src/main/java/com/dailyflow/app/reminders/ReminderScheduler.java`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/dailyflow/app/reminders/DoLaterSchedulingTest.java`

**Interfaces:**
- Consumes: `TaskLifecycleRepository.doLater(...)`, `dismissReminder(...)`, `pauseTask`, `cancelTask`.
- Produces:
  - `TaskQuickActionActivity.EXTRA_ACTION` values `DO_LATER`, `STOP`.
  - `ReminderScheduler.scheduleOneOff(Context, TaskEntity, String date, long triggerAt, String source, String reasonCode)`
  - pending one-off reminders re-enqueued by `rescheduleAll`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void doLaterWritesPostponementAndSurvivesRescheduleAll() {
    repository.doLater(task.id, date, LocalDateTime.of(2026, 5, 20, 15, 0),
            "BUSY", "", cb);
    assertEquals(1, postponementDao.countForTask(task.id));
    assertEquals(1, reminderDao.countScheduledForTask(task.id));

    ReminderScheduler.rescheduleAll(context);
    ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

    assertEquals(1, reminderDao.countScheduledForTask(task.id));
}

@Test
public void dismissReminderLeavesTaskStatusUntouched() {
    repository.dismissReminder(task.id, date, cb);
    assertEquals(TaskEntity.STATUS_TODO,
            completionDao.getForDateSync(task.id, date.toString()).status);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Expected: missing methods/sheets.

- [ ] **Step 3: Implement**

Do Later options: 10m, 30m, 1h, Tonight (20:00 or now+1h), Tomorrow (task reminder time or 09:00), custom. Optional reason. Stop labels: "Dismiss reminder", "Pause task", "Cancel task". No deletion.

- [ ] **Step 4: Run tests to verify they pass**

Run the scheduling test and WorkManager test.

- [ ] **Step 5: Checkpoint**

Run `assembleDebug`.

---

## Task 12: Timeline, notes, manual corrections and interrupted review

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/ui/tasks/TaskTimelineBottomSheet.java`
- Create: `app/src/main/java/com/dailyflow/app/ui/tasks/TaskNoteBottomSheet.java`
- Create: `app/src/main/java/com/dailyflow/app/ui/tasks/SessionCorrectionDialog.java`
- Create: `app/src/main/res/layout/bottom_sheet_task_timeline.xml`
- Create: `app/src/main/res/layout/bottom_sheet_task_note.xml`
- Create: `app/src/main/res/layout/dialog_session_correction.xml`
- Modify: `app/src/main/java/com/dailyflow/app/ui/tasks/TaskEditorActivity.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/TaskLifecycleRepository.java`
- Test: `app/src/test/java/com/dailyflow/app/data/repository/SessionCorrectionTest.java`

**Interfaces:**
- Consumes: `TaskActivityEventDao`, `TaskNoteDao`, `TaskTimeSessionDao`.
- Produces:
  - `correctSession(long sessionId, long startMillis, long endMillis, String note, Callback<LifecycleResult>)`
  - `addManualSession(long taskId, LocalDate date, long startMillis, long endMillis, String note, Callback<LifecycleResult>)`
  - timeline and note sheets.

- [ ] **Step 1: Write the failing tests**

```java
@Test
public void correctionKeepsOriginalAndInsertsReplacement() {
    TaskTimeSessionEntity original = closedSession(1_000L, 61_000L);
    sessionDao.insert(original);

    repository.correctSession(original.id, 1_000L, 121_000L, "forgot to stop", cb);

    TaskTimeSessionEntity stored = sessionDao.getByIdSync(original.id);
    assertEquals(TaskTimeSessionEntity.STATE_CORRECTED, stored.state);
    assertNotNull(stored.supersededBySessionId);
    assertEquals(120L, sessionDao.getByIdSync(stored.supersededBySessionId).durationSeconds);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Expected: missing correction method.

- [ ] **Step 3: Implement**

Timeline newest first, reason/note text. Note types with chips. Correction only for closed/interrupted sessions; active sessions must be paused first. Interrupted review shows a neutral warning and a time picker.

- [ ] **Step 4: Run tests to verify they pass**

Run the correction test and full unit suite.

- [ ] **Step 5: Checkpoint**

Run `assembleDebug`.

---

## Task 13: Overdue review

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/ui/tasks/OverdueReviewBottomSheet.java`
- Create: `app/src/main/res/layout/bottom_sheet_overdue_review.xml`
- Modify: `app/src/main/java/com/dailyflow/app/ui/home/HomeFragment.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/HomeViewModel.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/TaskLifecycleRepository.java`
- Test: `app/src/test/java/com/dailyflow/app/data/repository/OverdueReviewTest.java`

**Interfaces:**
- Consumes: `TaskOverdueReviewDao`, lifecycle repository.
- Produces:
  - `OverdueReviewCandidate firstUnreviewedOverdue()`
  - `reviewOverdue(long, LocalDate, String reasonCode, String explanation, String action, Callback<LifecycleResult>)`

- [ ] **Step 1: Write the failing test**

```java
@Test
public void sameOccurrenceIsReviewedOnlyOnce() {
    repository.reviewOverdue(task.id, date, "NO_TIME", "", "KEEP_OVERDUE", cb);
    assertNull(repository.firstUnreviewedOverdue());
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing method.

- [ ] **Step 3: Implement**

Unique row on `(taskId, occurrenceDate)`. One sheet at a time. Actions: Reschedule, Break into smaller tasks, Change priority, Keep overdue, Cancel. Reschedule preserves `originalDueDate`.

- [ ] **Step 4: Run test to verify it passes**

Run the test.

- [ ] **Step 5: Checkpoint**

Run `assembleDebug`.

---

## Task 14: Time Report and Daily Review UI

**Files:**
- Create: `app/src/main/java/com/dailyflow/app/ui/progress/TimeReportActivity.java`
- Create: `app/src/main/java/com/dailyflow/app/ui/progress/DailyReviewActivity.java`
- Create: `app/src/main/res/layout/activity_time_report.xml`
- Create: `app/src/main/res/layout/activity_daily_review.xml`
- Modify: `app/src/main/java/com/dailyflow/app/ui/progress/ProgressFragment.java`
- Modify: `app/src/main/java/com/dailyflow/app/viewmodel/ProgressViewModel.java`
- Modify: `app/src/main/res/layout/fragment_progress.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/dailyflow/app/ui/progress/ProgressReportUiTest.java`

**Interfaces:**
- Consumes: `TimeReportEngine`, `DailyReviewEngine`, repositories.
- Produces:
  - day/week/month report activity
  - daily review activity with three optional questions

- [ ] **Step 1: Write the failing UI test**

```java
@Test
public void progressShowsTrackedTimeAndReviewCards() {
    ProgressFragment fragment = launchFragment();
    assertNotNull(fragment.requireView().findViewById(R.id.card_tracked_time));
    assertNotNull(fragment.requireView().findViewById(R.id.card_daily_review));
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing layout ids.

- [ ] **Step 3: Implement**

Report shows total, per task/category/project, planned vs actual, similar-task average, hour buckets, manual/automatic, untracked. Caption clarifies tracked time is not the whole day. Daily review saves one row per date and can be skipped.

- [ ] **Step 4: Run test to verify it passes**

Run the UI test and `assembleDebug`.

- [ ] **Step 5: Checkpoint**

Run full unit suite.

---

## Task 15: Home priority order, important/overdue sections and polish

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/ui/home/HomeFragment.java`
- Modify: `app/src/main/res/layout/fragment_home.xml`
- Modify: `app/src/main/java/com/dailyflow/app/data/model/HomeData.java`
- Modify: `app/src/main/java/com/dailyflow/app/utils/ProgressCalculator.java`
- Create: `app/src/main/java/com/dailyflow/app/utils/HomeSections.java`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-ar/strings.xml`
- Test: `app/src/test/java/com/dailyflow/app/utils/HomeSectionsTest.java`

**Interfaces:**
- Consumes: `HomeData`, `ActiveTimer`.
- Produces:
  - `HomeSections.order(HomeData)` returning the ordered section keys
  - `HomeSections.important(List<TaskWithCategory>)`
  - `HomeSections.overdue(List<TaskWithCategory>)`
  - ordered Home sections
  - important tasks (HIGH priority or favorite)
  - overdue section
  - Arabic strings

- [ ] **Step 1: Write the failing order test**

```java
@Test
public void homeOrderPutsActiveTaskBeforeNextTask() {
    List<String> order = HomeSections.order(dataWithActiveTask());
    assertEquals(List.of("progress", "active", "next", "important", "reminders",
            "overdue", "quick_add"), order.subList(0, 7));
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing helper/sections.

- [ ] **Step 3: Implement**

Update layout order, add important/overdue sections, keep quick add. Add strings in both locales. Ensure RTL-safe start/end attributes.

- [ ] **Step 4: Run tests to verify they pass**

Run `HomeSectionsTest`, `MainActivityUiTest`, `assembleDebug`, `lintDebug`.

- [ ] **Step 5: Checkpoint**

Run full unit suite and lint.

---

## Task 16: Backup, docs, full regression and release

**Files:**
- Modify: `app/src/main/java/com/dailyflow/app/data/backup/BackupData.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/backup/BackupCodec.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/backup/BackupRepository.java`
- Modify: `app/src/main/java/com/dailyflow/app/data/repository/TaskRepository.java`
- Modify: `README.md`
- Modify: `docs/ACTIONS_AND_ROLES.md`
- Test: `app/src/test/java/com/dailyflow/app/data/backup/BackupCodecTest.java`
- Test: `app/src/androidTest/java/com/dailyflow/app/data/backup/BackupImportTest.java`

**Interfaces:**
- Consumes: all new entities.
- Produces:
  - `BackupCodec.SCHEMA_VERSION = 2`
  - v1 import compatibility
  - full round-trip
  - updated docs and gates

- [ ] **Step 1: Write the failing backup test**

```java
@Test
public void roundTripKeepsSessionsNotesAndNextAction() throws Exception {
    BackupData data = sampleDataWithLifecycleRows();
    BackupData decoded = BackupCodec.fromJson(BackupCodec.toJson(data));
    assertEquals(1, decoded.timeSessions.size());
    assertEquals("Write intro", decoded.completions.get(0).nextAction);
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: missing backup fields.

- [ ] **Step 3: Implement**

Export/import new tables in dependency order. Validate task references. Keep v1 import working with empty new lists. Update `clearAllData` order. Document notification actions, recovery, reports and v5 migration.

- [ ] **Step 4: Run tests to verify they pass**

Run `BackupCodecTest`, `BackupImportTest` compile, migration tests.

- [ ] **Step 5: Run all gates**

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat assembleDebugAndroidTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleRelease
```

Expected: all pass, APKs at `app/build/outputs/apk/debug/app-debug.apk` and `app/build/outputs/apk/release/app-release-unsigned.apk`.

- [ ] **Step 6: Final report**

Report:

- what is verified by automated tests
- what requires a physical device (notification actions in a killed process, reboot, lock-screen alarm, OEM battery restrictions)
- missing signing key, if still absent

---

## Self-Review

### Spec coverage

| Spec area | Task |
| --- | --- |
| Room v5, migrations, data preservation | 1 |
| Lifecycle statuses and transitions | 2, 5 |
| One active timer | 1, 5 |
| Start/pause/resume/complete/cancel/reopen | 5 |
| Time sessions, manual correction, interrupted recovery | 3, 5, 6, 12 |
| Next action | 1, 5, 8, 9 |
| Notification actions | 10 |
| Do Later | 11 |
| Stop / dismiss vs cancel | 11 |
| Pause reasons / completion notes | 7, 8, 10, 11, 12 |
| Activity timeline | 12 |
| Typed notes | 12 |
| Overdue review | 13 |
| Estimated vs actual, similar-task average | 3, 4, 14 |
| Time report | 4, 14 |
| Daily review | 4, 14 |
| Home dashboard | 9, 15 |
| Arabic / RTL | 15 |
| Backup | 16 |
| Existing functionality / regression | every checkpoint, 16 |

### Type consistency

- All lifecycle writes return `LifecycleResult`.
- `TaskTimeSessionEntity.activeSlot` is `Integer`, never `int`, so closed rows can be `NULL`.
- `TimeTrackingEngine.sessionSeconds(...)` is the only duration calculation used by reports and UI.
- `TaskCompletionEntity.nextAction` is the only next-action field; no duplicate task-level field.
- `TaskLifecycleRepository` is the only class that mutates `TaskCompletionEntity`, `TaskTimeSessionEntity` and activity events.

### Execution handoff

The workspace is not a git repository, so the executor must use build/test checkpoints after each task instead of commits. Implementation starts at Task 1 only after this plan is approved.

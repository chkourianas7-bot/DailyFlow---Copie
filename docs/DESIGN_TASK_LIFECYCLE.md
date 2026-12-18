# Task Lifecycle, Time Tracking and Review — Design

Status: approved with changes; implementation plan pending
Scope: native Android app, Java/XML, existing Room + MVVM + Repository architecture
Database target: Room v5

## 1. Goals

Add a complete task execution loop without rebuilding the rest of DailyFlow:

- explicit task lifecycle: To Do, In Progress, Paused, Completed, Cancelled
- automatic working-time sessions
- one active timer for the whole app
- status-aware reminder actions that write to the database
- Do Later and Stop, with optional reasons and notes
- optional next actions for unfinished work
- per-task activity timeline and typed notes
- overdue review without repeated nagging
- estimated vs actual time, reports and an optional daily review
- a Home dashboard that shows the active task and timer directly

## 2. Locked decisions

- **Occurrence-first lifecycle.** One-time tasks use the task row plus a completion row. Recurring tasks keep lifecycle state per scheduled day in `task_completions`, so one day can be paused or cancelled without rewriting the definition or another day's history.
- **Per-occurrence time tracking.** Sessions attach to `(taskId, occurrenceDate)`.
- **SKIPPED remains separate.** It still means "deliberately skipped this occurrence". CANCELLED is added for work the user has abandoned.
- **Completed uses the existing `DONE` constant.** UI copy becomes "Completed"; no data rewrite is needed.
- **Overdue remains derived.** It is never stored as a status.
- **Direct actions by default.** Start, Resume, Pause and Complete act immediately from the task card, detail and notification. Reasons and notes are optional follow-ups, never gates.
- **Choices only when a choice is inherent.** Do Later needs a time. Stop needs to distinguish dismissing a reminder from pausing or cancelling the task. Those are the only required chooser sheets in the notification flow.
- **No destructive migration.** Every existing row and existing feature stays intact.
- **No new libraries.** Java 17, Room 2.6.1, WorkManager, Material Components and the current executors are sufficient.

## 3. Domain model

### 3.1 Status values

`TaskEntity` and `TaskCompletionEntity` accept:

| Constant | UI label | Meaning |
| --- | --- | --- |
| `TODO` | To Do | Not started |
| `IN_PROGRESS` | In Progress | Active work, normally with a running session |
| `PAUSED` | Paused | Started earlier, temporarily stopped |
| `DONE` | Completed | Finished; `completedAt` is set |
| `CANCELLED` | Cancelled | Abandoned; history is kept |
| `SKIPPED` | Skipped | Deliberately skipped one occurrence |

`TaskEntity.status` remains the latest known status for compatibility. For a concrete occurrence, the status is read from `task_completions` first. This matches how the current app already resolves recurring-task state.

Overdue is computed:

```
scheduled date < today
and status not in (DONE, SKIPPED, CANCELLED)
and the task was scheduled on that date
```

Paused tasks can still be overdue for an earlier occurrence; today's pause does not erase yesterday's missed occurrence.

### 3.2 Allowed transitions

| From | Action | To | Side effects |
| --- | --- | --- | --- |
| TODO | Start | IN_PROGRESS | Open a session, set `startedAt` |
| TODO | Complete | DONE | Set `completedAt`, optional completion note |
| TODO | Cancel | CANCELLED | Set `cancelledAt`, optional reason |
| TODO | Skip | SKIPPED | Skip one occurrence |
| IN_PROGRESS | Pause | PAUSED | Close active session, record reason |
| IN_PROGRESS | Complete | DONE | Close active session, set `completedAt` |
| IN_PROGRESS | Cancel | CANCELLED | Close active session, set `cancelledAt` |
| PAUSED | Resume | IN_PROGRESS | Open a new session |
| PAUSED | Complete | DONE | Set `completedAt`; no session is open |
| PAUSED | Cancel | CANCELLED | Set `cancelledAt` |
| DONE | Reopen | TODO | Clear `completedAt`; keep the completion event |
| CANCELLED | Reopen | TODO | Clear `cancelledAt`; keep the cancellation event |
| SKIPPED | Reopen/Undo | TODO | Restore the occurrence |

A repeated action is a no-op: no second session, no duplicate event. This is the main defence against duplicate notification actions.

### 3.3 Available actions by status

| Status | Card/detail actions | Notification actions |
| --- | --- | --- |
| To Do | Start, Complete, Cancel, Do Later, Skip | Start, Do Later, Stop |
| In Progress | Pause, Complete, Cancel, Do Later | Pause, Complete, Do Later |
| Paused | Resume, Complete, Cancel, Do Later | Resume, Complete, Do Later |
| Completed | Reopen | none |
| Cancelled | Reopen | none |
| Skipped | Reopen | none |

## 4. Room v5 schema

### 4.1 `tasks` additions

| Column | Type | Default | Purpose |
| --- | --- | --- | --- |
| `estimatedMinutes` | INTEGER | 0 | Planned duration; 0 means not set |
| `project` | TEXT | `''` | Optional free-text project for reports |
| `originalDueDate` | TEXT | NULL | First due date ever set; never overwritten |

`originalDueDate` is backfilled from `dueDate` for existing rows. When the user edits a due date, the old value is preserved in this column and the change is logged.

### 4.2 `task_completions` additions

| Column | Type | Default | Purpose |
| --- | --- | --- | --- |
| `startedAt` | TEXT | `''` | First start timestamp |
| `pausedAt` | TEXT | `''` | Most recent pause timestamp |
| `cancelledAt` | TEXT | `''` | Cancellation timestamp |
| `reopenedAt` | TEXT | `''` | Most recent reopen timestamp |
| `overduePromptedAt` | TEXT | `''` | When the overdue question was shown |
| `estimatedMinutes` | INTEGER | 0 | Snapshot of the estimate for this occurrence |
| `nextAction` | TEXT | `''` | Optional "what to do next" note for unfinished work |

The snapshot keeps planned-vs-actual reports honest if the task estimate changes later. A value of 0 means "use the task estimate" for old rows.

`nextAction` is occurrence-specific. It is shown on the active-task card, in task detail, and when the user resumes or reopens the task. It is optional and may be edited at any time before the occurrence is completed. A snackbar after Pause offers "Add next action" as a shortcut, but never blocks the pause.

### 4.3 `task_time_sessions`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades on task deletion |
| `occurrenceDate` | TEXT | ISO date of the occurrence |
| `startedAtEpochMillis` | INTEGER | Wall-clock start |
| `endedAtEpochMillis` | INTEGER | Wall-clock end; 0 while running |
| `durationSeconds` | INTEGER | Closed duration; 0 while running |
| `state` | TEXT | `RUNNING`, `CLOSED`, `CORRECTED`, `INTERRUPTED` |
| `activeSlot` | INTEGER NULL | 1 only while running |
| `source` | TEXT | `AUTO`, `MANUAL`, `CORRECTION` |
| `bootCount` | INTEGER | Boot count at session start |
| `correctedSessionId` | INTEGER | Original session replaced by a correction |
| `supersededBySessionId` | INTEGER | Replacement created for this original |
| `note` | TEXT | Optional note |
| `createdAt` | TEXT | ISO local date-time |

Indices:

- `(taskId)`
- `(occurrenceDate)`
- `(startedAtEpochMillis)`
- `(state)`
- **unique `(activeSlot)`**

The unique active-slot index is what makes "only one active timer" a database invariant. Closed rows store `NULL`; SQLite permits many `NULL` values but only one `1`.

Rules:

- `RUNNING`: `endedAtEpochMillis = 0`, `durationSeconds = 0`, `activeSlot = 1`.
- `CLOSED`: `endedAtEpochMillis > 0`, `activeSlot = NULL`.
- `CORRECTED`: original history retained; `activeSlot = NULL`, `supersededBySessionId` points to the replacement.
- `INTERRUPTED`: recovered after a reboot; excluded from totals until the user corrects it.
- Corrections never update the original's times. They mark the original `CORRECTED` and insert a new `CORRECTION` row.
- Manual entries are `MANUAL` rows with both timestamps set.

### 4.4 `task_activity_events`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades |
| `occurrenceDate` | TEXT | ISO date |
| `type` | TEXT | Event type |
| `fromStatus` | TEXT | Previous status, empty when not applicable |
| `toStatus` | TEXT | New status, empty when not applicable |
| `reasonCode` | TEXT | Optional machine-readable reason |
| `reasonText` | TEXT | Optional explanation |
| `sessionId` | INTEGER | 0 when not tied to a session |
| `createdAt` | TEXT | ISO local date-time |

Event types:

`CREATED`, `STARTED`, `PAUSED`, `RESUMED`, `COMPLETED`, `CANCELLED`, `REOPENED`, `SKIPPED`, `POSTPONED`, `DEADLINE_CHANGED`, `NOTE_ADDED`, `SESSION_CORRECTED`, `OVERDUE_REVIEWED`, `REMINDER_DISMISSED`.

Reasons:

- Pause: `BREAK`, `INTERRUPTED`, `NEED_INFO`, `SWITCHING`, `OTHER`
- Overdue: `NO_TIME`, `TOO_BIG`, `BLOCKED`, `PRIORITY_CHANGED`, `FORGOT`, `OTHER`
- Postpone: `BUSY`, `NOT_NOW`, `WAITING`, `OTHER`

### 4.5 `task_notes`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades |
| `occurrenceDate` | TEXT | Empty for a task-wide note |
| `type` | TEXT | Note type |
| `content` | TEXT | Note text |
| `createdAt` | TEXT | ISO local date-time |
| `updatedAt` | TEXT | ISO local date-time |

Types: `PROGRESS`, `BLOCKER`, `IMPORTANT`, `DELAY_REASON`, `NEXT_ACTION`, `COMPLETION`.

Notes are optional and fast: one text field, a type chip row, and Save.

### 4.6 `task_postponements`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades |
| `occurrenceDate` | TEXT | Occurrence being postponed |
| `kind` | TEXT | `REMINDER`, `DEADLINE`, `OCCURRENCE` |
| `fromAt` | TEXT | Original reminder/deadline/occurrence |
| `toAt` | TEXT | New time/date |
| `reasonCode` | TEXT | Optional |
| `reasonText` | TEXT | Optional |
| `createdAt` | TEXT | ISO local date-time |

Do Later uses `REMINDER`: it schedules a one-off reminder and leaves `dueDate` untouched. Deadline edits and overdue rescheduling use `DEADLINE` or `OCCURRENCE`.

### 4.7 `task_reminders`

This is the delivery audit for reminders; the existing task reminder fields remain the canonical recurring schedule.

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades |
| `occurrenceDate` | TEXT | ISO date |
| `triggerAtEpochMillis` | INTEGER | Exact delivery moment |
| `reminderType` | TEXT | `NOTIFICATION` or `ALARM` |
| `status` | TEXT | `SCHEDULED`, `DELIVERED`, `DISMISSED`, `CANCELLED` |
| `source` | TEXT | `DEFAULT`, `DO_LATER`, `OVERDUE`, `ALARM_SNOOZE` |
| `reasonCode` | TEXT | Optional |
| `createdAt` | TEXT | ISO local date-time |
| `updatedAt` | TEXT | ISO local date-time |

When a task is rescheduled, old pending rows for that task are marked `CANCELLED` and a new row is inserted. This gives the notification action a stable record and makes duplicate delivery visible.

### 4.8 `task_overdue_reviews`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `taskId` | INTEGER FK | Cascades |
| `occurrenceDate` | TEXT | ISO date |
| `promptedAt` | TEXT | When the question was first shown |
| `reasonCode` | TEXT | Optional quick reason |
| `explanation` | TEXT | Optional free text |
| `action` | TEXT | `RESCHEDULE`, `BREAK_DOWN`, `CHANGE_PRIORITY`, `KEEP_OVERDUE`, `CANCEL` |
| `decidedAt` | TEXT | When the user decided |

Unique index: `(taskId, occurrenceDate)`.

That unique row is how the app remembers "already asked" and avoids forcing the same question again for the same occurrence.

### 4.9 `daily_reviews`

| Column | Type | Purpose |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `date` | TEXT unique | ISO date |
| `completedCount` | INTEGER | Snapshot for the day |
| `inProgressCount` | INTEGER | Snapshot for the day |
| `postponedCount` | INTEGER | Snapshot for the day |
| `trackedSeconds` | INTEGER | Snapshot for the day |
| `achievements` | TEXT | What went well |
| `unfinishedPriorities` | TEXT | What remains important |
| `answerOne` | TEXT | Optional question 1 |
| `answerTwo` | TEXT | Optional question 2 |
| `answerThree` | TEXT | Optional question 3 |
| `createdAt` | TEXT | ISO local date-time |
| `updatedAt` | TEXT | ISO local date-time |

The three questions are:

1. What went well today?
2. What got in the way?
3. What is the one priority for tomorrow?

Snapshots are written when the review is saved so a later task edit does not rewrite an old review.

## 5. Migration 4 -> 5

`DatabaseMigrations.MIGRATION_4_5`:

1. `ALTER TABLE tasks ADD COLUMN estimatedMinutes INTEGER NOT NULL DEFAULT 0`
2. `ALTER TABLE tasks ADD COLUMN project TEXT NOT NULL DEFAULT ''`
3. `ALTER TABLE tasks ADD COLUMN originalDueDate TEXT`
4. `UPDATE tasks SET originalDueDate = dueDate WHERE dueDate IS NOT NULL`
5. Add the seven `task_completions` columns with `NOT NULL DEFAULT ''` or `0`, including `nextAction`.
6. Create the new tables and their indices.
7. Create the unique `index_task_time_sessions_activeSlot` index.

No table is dropped or recreated. `DatabaseMigrations.ALL` gains `MIGRATION_4_5`; `AppDatabase` moves to version 5 and registers the new entities and DAOs.

Migration test coverage:

- 4 -> 5 keeps tasks, completions, reading data and settings.
- `originalDueDate` is backfilled.
- Existing statuses, including `SKIPPED`, survive.
- New tables accept rows and cascade on task delete.
- The unique active-slot index allows one `1` and many `NULL`s.
- Full chain 1 -> 5 still validates.

## 6. Repository and write rules

### 6.1 Responsibilities

- `TaskRepository` stays the task CRUD/query/reminder facade.
- New `TaskLifecycleRepository` owns transitions, sessions, activity events, notes, postponements, overdue reviews and daily reviews.
- Existing `TaskRepository.setStatus`/`toggleDone` become thin delegates to `TaskLifecycleRepository`, so there is only one write path.
- Pure helpers keep the logic testable without Android:
  - `TaskLifecycleRules`: transition validity, available actions, overdue derivation.
  - `TimeTrackingEngine`: duration, formatting, aggregation, hour buckets, corrections.
  - `TimeReportEngine`: report totals and planned-vs-actual.
  - `DailyReviewEngine`: day counts and review defaults.

### 6.2 Transaction boundaries

Every lifecycle action runs inside `database.runInTransaction`:

1. load task and occurrence
2. validate the transition
3. ensure the completion row exists
4. close/open the session
5. update completion and task status
6. insert the activity event
7. insert a note if supplied
8. update reminder/widget state after the transaction

A failed validation or a unique-index conflict rolls the whole transaction back.

### 6.3 One active timer

`startTask(taskId, date, pausePrevious, callback)`:

- If no active session exists, open one.
- If the same task/occurrence is already running, return success without a second session.
- If another task is running and `pausePrevious == false`, return `LifecycleResult.CONFLICT` with the active task title. The UI asks: "Pause <title> and start this task?"
- If `pausePrevious == true`, close the previous session with reason `SWITCHING`, mark the previous occurrence `PAUSED`, log the pause, then start the new session in the same transaction.
- If the unique active-slot insert still races, return `CONFLICT`; no partial state is committed.

`LifecycleResult` fields: `outcome` (`SUCCESS`, `CONFLICT`, `NOT_FOUND`, `INVALID`, `NO_ACTIVE_SESSION`), `taskId`, `activeTaskId`, `activeTaskTitle`, `message`.

### 6.4 Session operations

- `start`: requires TODO or PAUSED; opens a session.
- `pause`: requires IN_PROGRESS; closes the active session; accepts optional reason.
- `resume`: requires PAUSED; opens a new session.
- `complete`: any non-terminal status; closes any active session; sets `completedAt`; optional note.
- `cancel`: any non-terminal status; closes any active session; sets `cancelledAt`; optional reason.
- `reopen`: requires DONE or CANCELLED; sets TODO and clears the terminal timestamp.
- `skip`: closes any active session and sets SKIPPED.
- `addManualSession`: accepts start/end, validates end > start, inserts a `MANUAL` row.
- `correctSession`: marks the original `CORRECTED`, inserts a `CORRECTION` row, logs `SESSION_CORRECTED`. The original is never deleted or overwritten.
- `addNote`: inserts a typed note and logs `NOTE_ADDED`.
- `setNextAction`: updates `task_completions.nextAction` for the occurrence and logs `NOTE_ADDED` only when the value actually changes.

`TaskRepository.saveTask` also writes activity history: `CREATED` for a new task, and `DEADLINE_CHANGED` when `dueDate` changes. It sets `originalDueDate` the first time a due date exists and never overwrites that original value afterwards.

### 6.5 Idempotence and duplicate notification actions

- A transition that is already in the requested state returns success without writing.
- Activity events are only written when a status or session actually changes.
- `task_reminders` status is updated in the same transaction.
- A duplicate "Complete" cannot close a session twice because closing updates only rows where `endedAtEpochMillis = 0`.
- A duplicate "Start" cannot create a second running session because of the unique active-slot index.

### 6.6 App restart and reboot recovery

- Store `bootCount` on every session using `Settings.Global.BOOT_COUNT`.
- Every already-closed session keeps its recorded `durationSeconds`; recovery never rewrites closed history.
- On normal app process restart in the same boot, the session stays `RUNNING`; the timer is recomputed from `startedAtEpochMillis`.
- On boot or after a boot-count change, a `RUNNING` session is marked `INTERRUPTED`, `activeSlot = NULL`, and contributes **zero** to working-time totals. Its start timestamp is preserved.
- Uncertain time is never automatically counted as working time. Home/task detail shows "Session interrupted by restart — review time."
- The user can review an interrupted session and enter a corrected end time. That creates a `CORRECTION` row; the interrupted original remains and stays excluded.
- Recovery also closes sessions attached to occurrences that are already DONE or CANCELLED.
- `DailyFlowApp.onCreate` and `BootReceiver` both invoke recovery; recovery is idempotent.

## 7. Notification behaviour

### 7.1 Delivery

`ReminderWorker`/alarm delivery loads the task, occurrence date and status, then `NotificationHelper` builds the correct action set.

- To Do: **Start**, **Do Later**, **Stop**
- In Progress: **Pause**, **Complete**, **Do Later**
- Paused: **Resume**, **Complete**, **Do Later**

Every action PendingIntent carries `taskId`, `occurrenceDate` and the action. Request codes are action-specific, so PendingIntents do not overwrite one another.

### 7.2 Direct versus chooser actions

- **Start** runs immediately through `TaskNotificationActionReceiver`.
- **Resume** runs immediately through `TaskNotificationActionReceiver`.
- **Pause** runs immediately: the timer stops and the occurrence becomes PAUSED. No reason is requested first.
- **Complete** runs immediately: the active session closes and the occurrence becomes DONE. No note is requested first.
- **Do Later** opens the compact Do Later sheet because a time choice is required.
- **Stop** opens the compact Stop sheet because dismissing a reminder, pausing the task and cancelling the task are different outcomes.

After Pause, in-app feedback offers an optional "Add reason" shortcut. After Complete, it offers an optional "Add note" shortcut. Both are skippable and are also available later from task detail/history. The notification is cancelled after every action; Do Later creates a fresh scheduled reminder. There is no mandatory reason or note dialog.

### 7.3 Do Later

Options:

- 10 minutes
- 30 minutes
- 1 hour
- Tonight: today at 20:00 local; if that time has passed, one hour from now
- Tomorrow: tomorrow at the task reminder time, or 09:00 when no time is set
- Pick date and time
- Optional reason

The choice is written to `task_postponements` and `task_reminders`, the occurrence is logged as `POSTPONED`, and a one-off WorkManager job (or exact alarm when the task uses alarms) is scheduled. `dueDate` and `originalDueDate` are not changed.

One-off reminders use their own unique work name per `task_reminders` row, so they do not collide with the task's normal unique reminder work. `ReminderScheduler.rescheduleAll` re-enqueues pending one-off rows after boot, time changes and app updates; Do Later is not lost by a reboot.

### 7.4 Stop

- **Dismiss reminder**: cancel only the scheduled reminder, log `REMINDER_DISMISSED`, leave the task status untouched. This is explicitly labelled "Dismiss reminder", not "Cancel task".
- **Pause task**: transition to PAUSED. No reason is required.
- **Cancel task**: transition to CANCELLED. The task, occurrences, notes and sessions remain.

Stop never deletes a task, occurrence or session.

### 7.5 Pause reasons and completion notes

Reasons: `BREAK`, `INTERRUPTED`, `NEED_INFO`, `SWITCHING`, `OTHER`, plus optional free text. Notes can be typed later as `COMPLETION`, `PROGRESS`, `BLOCKER`, `IMPORTANT`, `DELAY_REASON` or `NEXT_ACTION`.

Nothing is mandatory. Pause and Complete write the state change first; reason/note entry is a follow-up shortcut. The activity event stores the reason when one is supplied.

### 7.6 Alarm compatibility

The existing alarm stack stays: `AlarmService` + full-screen `AlarmActivity` + `AlarmActionReceiver`. Alarm Done now goes through `TaskLifecycleRepository.complete`, so any active session is closed. Snooze and Dismiss keep their current behaviour. Alarm notification actions are not redesigned in this phase.

## 8. Overdue review

- The Home screen offers one overdue review at a time for the oldest unreviewed occurrence.
- The unique `(taskId, occurrenceDate)` row prevents repeat prompting, including after dismissal.
- Quick reasons: no time, too big, blocked/waiting, priorities changed, forgot, other.
- Optional explanation.
- Actions:
  - **Reschedule**: date/time picker; preserve `originalDueDate`; log `POSTPONED`/`DEADLINE_CHANGED`.
  - **Break into smaller tasks**: open the task editor with the subtask section focused.
  - **Change priority**: LOW/NORMAL/HIGH; log `OVERDUE_REVIEWED`.
  - **Keep overdue**: record the choice; do not ask again for that occurrence.
  - **Cancel**: transition to CANCELLED.
- No shaming copy. The sheet is informative, not a blocking error.

## 9. Time report

New `TimeReportActivity`, launched from a Progress card.

Ranges: day, week, month. Sections:

- total tracked time
- per task
- per category
- per project (optional `project` field; empty groups as "No project")
- planned vs actual (`estimatedMinutes` snapshot vs tracked), with a neutral difference label
- average actual duration for similar tasks (same category or project, completed sessions only)
- most active hours (24 buckets, session overlap split across midnight)
- manual time (`MANUAL` rows) versus automatic time (`AUTO` rows)
- tasks with no tracked time (untracked), not "the rest of the day"

A persistent caption states: "Tracked time is the time you started a timer. It is not the whole day."

Sessions in `CORRECTED` or `INTERRUPTED` state are excluded until corrected. `CORRECTION` and `MANUAL` rows count.

## 10. Daily review

Optional card in Progress. Opens `DailyReviewActivity` with:

- completed, in-progress, postponed counts
- total tracked time and distribution by category/project
- achievements
- unfinished priorities
- the three optional questions

Saving writes one `daily_reviews` row for the date. The form is designed for under two minutes: counters are read-only, only three text fields are free-form, and Save is always available.

## 11. Home dashboard

Priority order:

1. greeting and date
2. today progress
3. **active task card** with live timer and Start/Pause/Resume/Complete
4. next task
5. important tasks (high priority or favorite)
6. upcoming reminders
7. overdue tasks
8. quick add
9. categories/reading cards already present

The active card uses `Chronometer` so the UI ticks without a database write every second. It shows the optional next action when one exists. Starting another task from the card/list shows the "Pause the current task?" dialog only because switching timers requires a real choice.

Task cards gain:

- status pill with a distinct colour for Paused and Cancelled
- a primary action button: Start, Pause, Resume, Reopen
- overflow actions for Complete, Cancel, Do Later, Add note, History
- small elapsed-time label when a session exists
- the next action as a one-line hint for paused/unfinished work

Cancelled and skipped occurrences are excluded from progress percentages and overdue review; they remain visible in the task list with muted styling.

## 12. Task detail, timeline and notes

`TaskEditorActivity` gains a "Tracking & history" section:

- estimated duration
- optional next action
- total tracked time
- session count
- latest sessions with Correct action, including interrupted sessions
- activity timeline (last 5 events) and "View all"
- typed note entry
- Timeline bottom sheet shows all events newest first, grouped by date.

The next action is a single optional line. It is shown when the task is resumed or reopened, and on the Home active-task card. No extra screen is required to use it.

Task creation remains fast:

- essential: title, due date, priority
- optional under "More options": estimated duration, project, notes, subtasks, reminder
- category stays backed by an existing default category when the user does not choose one, so the non-null schema and current task lists keep working without adding friction
- the existing optional reading-tracker link remains; no new goal entity is introduced in this phase

## 13. UI components

New or changed:

- `TaskPrimaryActionButton` behaviour in `item_task.xml` / `TaskAdapter`
- `ActiveTaskCard` in `fragment_home.xml`
- `DoLaterBottomSheet` (required time choice)
- `StopReminderBottomSheet` (dismiss reminder vs pause vs cancel)
- `PauseReasonBottomSheet` (optional follow-up, never blocks the pause)
- `TaskNoteBottomSheet` (optional follow-up, opened explicitly)
- `TaskTimelineBottomSheet`
- `OverdueReviewBottomSheet`
- `TaskQuickActionActivity` (transparent host only for Do Later and Stop from the shade)
- `TimeReportActivity`
- `DailyReviewActivity`

Pause and Complete do not open a blocking sheet. Their optional reason/note shortcut appears in a snackbar after the action and in task detail. All new screens use existing spacing/typography/colour tokens, light/dark/system themes, and RTL-safe layouts. New strings go in both `values/strings.xml` and `values-ar/strings.xml`.

## 14. Backup and data maintenance

- `BackupData` gains lists for sessions, events, notes, postponements, reminders, overdue reviews and daily reviews.
- `BackupCodec.SCHEMA_VERSION` becomes 2. Version 1 backups remain importable with empty new tables and defaults.
- Import order: categories, tasks, completions, subtasks, reading data, then lifecycle tables.
- Validation rejects sessions/events/notes whose task id is missing.
- `TaskRepository.clearAllData` deletes the new tables in dependency order before tasks.
- Task deletion cascades lifecycle rows.
- Running sessions are exported as-is; import restores them and recovery runs after restore.

## 15. Statistics and existing behaviour

- `ProgressCalculator` recognises `PAUSED` and `CANCELLED`.
- `SKIPPED` and `CANCELLED` do not count as done or missed.
- `IN_PROGRESS` still counts as in-progress.
- `PAUSED` counts as unfinished, not missed, for the same day.
- Overdue detection excludes terminal states.
- `TaskFilter` gains `PAUSED`; `CANCELLED` appears under All with muted styling.
- Existing habit `pausedUntil` continues to mean "not scheduled on these dates". It is separate from a single occurrence's PAUSED status.
- Existing reading-tracker completion calls still work; completing a linked task goes through the lifecycle repository so sessions close correctly.

## 16. Tests

### 16.1 Pure unit tests

`TaskLifecycleRulesTest`:

- all allowed transitions
- all blocked transitions
- action sets per status
- overdue derivation
- reopen clears terminal state
- skipped and cancelled are not missed

`TimeTrackingEngineTest`:

- duration calculation
- active elapsed time
- negative/clock-change clamp
- formatting
- aggregation by task/category/project/day/week/month
- hour buckets including midnight overlap
- manual vs automatic
- corrected sessions excluded from totals
- interrupted sessions contribute zero until corrected

`TimeReportEngineTest`:

- planned vs actual
- untracked tasks
- empty ranges
- no division by zero

`DailyReviewEngineTest`:

- counts
- tracked seconds
- snapshot stability

### 16.2 Robolectric repository tests

- start opens one session
- starting another returns CONFLICT
- "pause previous and start" closes one and opens one
- pause closes the active session and preserves duration
- resume opens a new session
- complete closes the active session and sets a timestamp
- cancel closes the active session
- reopen clears the terminal timestamp
- duplicate complete/start creates no second event or session
- manual correction keeps the original and inserts a replacement
- next action survives pause, resume and reopen; it is cleared only when the user clears it or the occurrence is completed
- Do Later records a postponement and a reminder
- Stop dismiss/pause/cancel never deletes
- overdue review unique row prevents repeat
- app restart keeps a running session; boot-count change marks it interrupted
- interrupted session duration is excluded until corrected
- Start, Resume, Pause and Complete notification actions update the database in one step
- duplicate notification actions do not create extra sessions or events

### 16.3 Migration, backup and existing suite

- 4 -> 5 migration test
- full 1 -> 5 chain
- backup round-trip with all new tables
- v1 backup import
- all existing 32+ unit tests remain green

## 17. Implementation phases

1. **Schema and migration:** entities, DAOs, `AppDatabase` v5, `MIGRATION_4_5`, migration tests.
2. **Lifecycle core:** `TaskLifecycleRules`, `TimeTrackingEngine`, `TaskLifecycleRepository`, recovery, unit tests.
3. **Task UI:** status pill, direct primary actions, active timer card, next action, conflict dialog.
4. **Notifications:** status-aware direct Start/Resume/Pause/Complete, Do Later/Stop chooser sheets, reminder audit.
5. **History:** timeline, typed notes, manual correction including interrupted sessions, overdue review.
6. **Reports and review:** Time Report, Daily Review, Progress cards.
7. **Polish:** Home priority order, Arabic strings, backup, README, full gates.

## 18. Verification gates

- `testDebugUnitTest`
- `assembleDebug`
- `assembleDebugAndroidTest`
- `lintDebug`
- `assembleRelease`
- migration tests and new lifecycle tests
- manual phone checklist documented, with device-dependent items explicitly marked unverified

## 19. Explicitly not in scope

- cloud sync or accounts
- a project entity/CRUD; project is an optional text field
- wearable or desktop clients
- rewriting the alarm engine
- removing `SKIPPED`, habit `pausedUntil`, or reading-tracker data
- automatic tracking of time outside explicit Start/Resume actions

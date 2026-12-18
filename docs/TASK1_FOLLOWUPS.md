# Task 1 Review Follow-ups

Status: documented at the Task 1 checkpoint. Nothing here changes the approved v5 schema.
These items must be closed before the lifecycle feature ships.

## 1. Historical data protection

### Current behavior (verified in code)

- `TaskRepository.deleteTask(long, Callback)` calls `taskDao.deleteById(taskId)`.
- Every new lifecycle table declares
  `FOREIGN KEY(taskId) REFERENCES tasks(id) ON DELETE CASCADE`.
- `task_completions` and `subtasks` already used the same cascade before v5.
- Therefore an ordinary delete removes the task row and, by cascade, its completion
  rows, time sessions, activity events, notes, postponements, reminder audit rows and
  overdue reviews. The rows are gone; there is no soft-delete flag.
- `TaskRepository.archiveTask(long, Callback)` sets `tasks.isArchived = 1`, cancels
  reminders and refreshes the widget. Every history row stays intact.
- UI paths that currently call `deleteTask`: `TasksFragment` overflow,
  `HomeFragment` overflow, and `TaskEditorActivity`.

This behavior is intentional SQL design, but it conflicts with the product rule that
ordinary task removal should prefer archiving.

### Required change before the lifecycle UI ships

- Route the ordinary "Delete" action to `archiveTask` (or rename it "Archive").
  Archiving is the default because reports need historical sessions.
- If a permanent delete remains, expose it only as a separate, explicit destructive
  action with a confirmation that states the consequence.
- Never delete automatically: no migration, cleanup job, boot recovery or notification
  action may permanently delete a task.
- `Stop` in notifications must never delete (already a design rule).

### Intentional permanent deletion (target contract)

- Confirmation copy must say that the task, its tracked time and its activity history
  will be removed and cannot be undone without a backup.
- Available only from the task editor / overflow menu, never from a notification.
- It is the only path allowed to cascade history rows.
- Reading-tracker data is not deleted by task deletion: there is no foreign key from
  reading tables to tasks. Only the task's optional `readingBookId` link disappears.
- Deletion is immediate. The manual SAF backup is the only recovery path.

### Gap until the lifecycle write path lands

Ordinary deletion is still destructive from the existing overflow menu. This is a known
gap, scheduled for Task 3 (repository) and Task 4 (UI). It was not introduced by v5;
v5 only makes the cascade larger because more history is now stored.

## 2. Room schema validation

- The Robolectric test `TaskLifecycleMigrationTest` is kept. It executes
  `MIGRATION_4_5` against a real version-4 schema and asserts:
  row preservation, `SKIPPED` preservation, `originalDueDate` backfill, new-column
  defaults, unique active timer, unique overdue review, and FK cascade.
- Before release, `DatabaseMigrationTest` must run through
  `MigrationTestHelper.runMigrationsAndValidate` on an emulator or physical device:

  ```powershell
  $env:JAVA_HOME="C:\Users\Anas\AppData\Local\Temp\opencode\df-tools\jdk\jdk-17.0.21.1+2"
  .\gradlew.bat connectedDebugAndroidTest
  ```

  That validates column names/affinity/NOT NULL, index names and uniqueness, foreign
  keys and delete actions, and table presence for both 4 -> 5 and the full 1 -> 5 chain.
- No device or emulator was available at the Task 1 checkpoint, so this is
  **not yet executed**.
- The generated `5.json` was compared against the migration DDL and matches. That is a
  review aid, not a replacement for `runMigrationsAndValidate`.
- Release gate: do not ship until `connectedDebugAndroidTest` is green.

## 3. Backup compatibility

- `BackupCodec` currently accepts only `TODO`, `IN_PROGRESS`, `DONE` and `SKIPPED`.
  `PAUSED` and `CANCELLED` would be rejected by validation today.
- Safe for now: no production code path can persist those two statuses yet.
- Task 16 must extend backup before the lifecycle UI is released:
  - accept `PAUSED` and `CANCELLED`
  - export/import time sessions, activity events, notes, postponements, reminders,
    overdue reviews and daily reviews
  - preserve `nextAction`, lifecycle timestamps and estimate snapshots
  - backup schema version 2 with v1 import compatibility
  - validate task references and import in dependency order
  - round-trip tests including an `INTERRUPTED` session and a corrected session

## 4. Scope control

No deletion, backup, notification or UI behavior was changed in Task 1. Deferred owners:

| Item | Owner |
| --- | --- |
| Archive-by-default + permanent-delete confirmation | Task 3 / Task 4 |
| `clearAllData` also clears `daily_reviews` | Task 3 |
| Backup schema v2 and lifecycle tables | Task 16 |
| Device `runMigrationsAndValidate` gate | Task 16 / release |
| Muted styling for `CANCELLED` / `SKIPPED` | Task 7 / Task 15 |

## 5. Task 2 observation: StatsEngine exclusion

`StatsEngine` still checks only `SKIPPED` in its category totals, habit totals and streak
calculation. It does not yet exclude `CANCELLED`. This is harmless today because no
production path writes `CANCELLED`, but it must be updated when the lifecycle UI starts
using cancellation (Task 4 / Task 15), otherwise cancelled occurrences would count as
missed in Progress > Stats. `ProgressCalculator` was updated in Task 2; `StatsEngine` was
kept out of scope to avoid expanding the checkpoint.

## 6. Task 8 review notes

- **Dedicated Add note / History UI is still pending.** The task editor overflow items
  "Add note" and "History" currently open the task detail/editor. Task 8 kept the
  activity timeline and typed notes out of scope; Task 12 owns the dedicated note sheet,
  timeline bottom sheet and manual-correction entry points. Do not treat those overflow
  items as finished lifecycle features before Task 12.
- **Physical-device / UI verification is a pre-release gate.** Task 8's tracking card,
  next-action save path and session correction are covered by Robolectric tests plus
  `assembleDebug`, but no device or emulator has run them. Add a manual phone pass
  (light/dark, Arabic RTL, process death, time pickers around midnight) to the
  pre-release checklist next to `connectedDebugAndroidTest`.


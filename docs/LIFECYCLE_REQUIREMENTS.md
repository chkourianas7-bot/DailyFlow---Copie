# Lifecycle, Time Tracking and Data-Integrity Requirements

Approved after the Task 3 review. These are standing constraints for the remaining
phases, not a feature list. Each item names the phase that must prove it.

## 1. Timer accuracy

- [x] Stored sessions keep wall-clock `startedAtEpochMillis` / `endedAtEpochMillis` for
  display and reporting.
- [x] **Task 9** — live ticking must use `SystemClock.elapsedRealtime()` (for example a
  `Chronometer` base), never `System.currentTimeMillis()` per tick, so a wall-clock or
  timezone change cannot make the visible timer jump or go backwards. The duration is
  seeded from the wall clock once per session, then advanced only monotonically
  (`MonotonicElapsedTest`, `HomeActiveTimerTest`).
- [x] **Task 4** — report math clamps clock changes: an end earlier than its start
  contributes `0`, never a negative duration. Covered by
  `TimeReportEngineTest.clockChangeWithEarlierEndClampsToZeroAndKeepsOriginalRow`.
- [x] **Task 4** — recorded `occurrenceDate` is timezone-independent; changing the
  device zone does not move existing sessions between report days. Covered by
  `recordedOccurrenceDateIsTimeZoneIndependent`.
- [x] **Task 4** — legacy rows with a blank occurrence date fall back to the session
  start date in the report zone. Covered by
  `blankOccurrenceDateFallsBackToTheSessionStartDate`.
- [x] **Task 3 / 6** — process death does not reset the active row; reboot recovery
  marks an uncertain session `INTERRUPTED` with zero counted time. Covered by
  `TimeTrackingRecoveryTest` (6 cases).
- [ ] Physical-device verification of a real reboot and of the live timer across
  process death remains a release requirement.

## 2. Database integrity

- [x] Unique nullable `task_time_sessions.activeSlot` index allows exactly one running
  session.
- [x] Every lifecycle mutation runs inside `AppDatabase.runInTransaction`; validation
  happens before writes; constraint failures roll back and return `CONFLICT`.
- [x] Duplicate Start/Pause/Resume/Complete/Reopen/Skip/Cancel/Do Later/Dismiss/overdue
  review are idempotent and add no duplicate rows or events.
- [ ] **Release requirement** — real-device SQLite concurrency testing (two processes /
  notification actions racing a foreground action). Robolectric covers the in-process
  race only.
- [ ] **Release requirement** — `MigrationTestHelper.runMigrationsAndValidate` 4→5 must
  run on a device/emulator before release; it currently compiles but cannot execute
  without a target.

## 3. Historical data

- [x] Closed sessions are never updated or deleted by ordinary lifecycle actions.
- [x] Corrections are append-only: the original becomes `CORRECTED`, a replacement row
  is inserted, and repeating the identical correction is a no-op.
- [x] Reopening preserves every session and the occurrence `nextAction`.
- [x] Ordinary task deletion archives; `deleteTaskPermanently` is the explicit cascade.
- [ ] **Task 7/8/12** — UI must never route the ordinary Delete action to
  `deleteTaskPermanently`.

## 4. UI behavior

- [ ] **Task 7/8/12** — Complete, Archive, Cancel, Skip and Permanently Delete must be
  labelled and placed distinctly. Complete/Cancel/Skip are occurrence actions; Archive
  removes the task from lists but keeps history; Permanently Delete is destructive.
- [ ] **Task 12 / release** — permanent deletion must not appear as an ordinary list or
  card action. It belongs behind an explicit destructive confirmation reachable only
  from archived-task management.
- [x] **Task 3** — the existing delete dialog copy now says the task is archived and its
  history stays available (EN + AR).

## 5. Deferred requirements

- [ ] **Reminder delivery follow-up (Task 11 review)** — one-off `task_reminders` rows
  are not yet transitioned to `DELIVERED` when their WorkManager job or exact alarm
  fires. `rescheduleAll` skips rows whose `triggerAtEpochMillis` is in the past, so a
  fired reminder is not re-delivered, but its audit row remains `SCHEDULED` until the
  user dismisses or cancels it. A later delivery update must mark the exact fired row
  `DELIVERED` in the same step that posts/sounds the reminder, without re-arming it or
  duplicating the notification. This is a reminder-delivery follow-up, not Task 12.
- [ ] **StatsEngine** — `CANCELLED` occurrences must be excluded from progress
  calculations. `ProgressCalculator` already does this; `StatsEngine` still excludes
  only `SKIPPED` and must be updated on the planned schedule.
- [ ] **Task 16** — `BackupCodec` must accept `PAUSED` and `CANCELLED`, export/import all
  seven lifecycle tables, and keep v1 imports working.
- [ ] **Task 16** — update `docs/TASK1_FOLLOWUPS.md` once backup and schema validation
  are no longer deferred.

## Task 4 semantics (as implemented)

- Sessions are selected by the local `occurrenceDate` stored on them.
- `RUNNING` and `CLOSED` sessions count; `INTERRUPTED` and superseded `CORRECTED`
  sessions contribute zero.
- Manual (`MANUAL`) and automatic (`AUTO`/`CORRECTION`) seconds are reported separately.
- Planned minutes prefer the per-occurrence completion snapshot, then the task estimate;
  differences are signed and neutral.
- Similar-task averages use closed sessions from tasks sharing a category or a non-empty
  project.
- Untracked tasks are non-archived tasks with a non-cancelled/skipped completion in the
  range and no tracked seconds.
- Daily review counts are DONE, IN_PROGRESS, PAUSED, and distinct postponed occurrences;
  distribution reuses the day's time report so both screens agree.

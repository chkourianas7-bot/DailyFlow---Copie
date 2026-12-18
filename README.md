# DailyFlow

DailyFlow is a fully native Android app for planning daily tasks, tracking recurring habits, and reviewing progress. Everything is stored locally on the device: no accounts, no cloud sync, no analytics, and no internet dependency.

The interface follows the DailyFlow visual design: a calm green palette, white cards with 20dp corners and 1dp borders, a floating rounded bottom bar with a raised Add button, status pills and full light/dark support.

## Features

### Home dashboard
- Time-aware greeting and today's date.
- Circular daily progress summary with done/total counts.
- **Next up** card showing the next open task (priority-aware).
- Today's tasks grouped into Overdue, Morning, Afternoon, Evening and Anytime sections.
- Swipe right to complete, swipe left to move to tomorrow, with an **Undo** snackbar.
- Category overview cards with per-category progress.
- Quick add: one-line capture plus a **More options** bottom sheet for category, time and priority.
- Optional daily summary notification.
- Home-screen widget with today's completion and the next three tasks.

### Tasks
- Full task list grouped by category.
- Filter by all, open, done, and favorites.
- Search by title or description.
- Create and edit tasks with:
  - Title and description
  - Category
  - One-time or recurring type
  - Daily, weekdays, weekends, weekly, or specific-weekday recurrence
  - Start date and optional due date
  - Reminder type: **None**, **Notification**, or **Alarm**
  - Per-reminder alarm/notification sound
  - Priority: **Low**, **Normal**, or **High**
  - Subtasks / steps
  - Favorite flag
- Task actions: edit, change status (To do / In progress / Done / **Skipped**), favorite, move category, **pause habit**, **skip today**, **move to tomorrow**, delete.
- Long-press any task row on Home or Tasks to delete it after a confirmation; the editor does not open.
- Paused habits disappear from Today until they resume.
- Archived tasks are excluded from active views.

### Progress and statistics
- Monthly calendar with a completion indicator for every day.
- Accessible day status (complete, partial, none, neutral) that does not rely on color alone.
- Day detail dialog listing each scheduled task and its status.
- Month summary: completion percentage, completed tasks, remaining tasks, best day.
- Current and best streaks overall, plus **per-habit streaks**.
- 7 / 30 / 90 day trend with delta versus the previous equal window.
- Category breakdown, habit ranking (last 30 days), weekday pattern and a scrollable year heatmap whose days open a day detail.
- Accessible summaries and empty states; all custom charts are Canvas views.

### Profile / settings
- Editable display name and initials.
- Theme selection: Light, Dark, or follow System (persisted).
- Notification master switch.
- Default reminder time.
- Default alarm sound and default notification sound (system picker, Default/Silent, or a custom audio file via SAF).
- Snooze duration: 5 / 10 / 15 minutes.
- Alarm volume, vibration, full-screen alerts, and auto-stop (off / 1 / 5 / 10 / 15 minutes, default 1 minute).
- **Test alarm** button.
- Daily summary notification toggle.
- Exact-alarm permission status.
- Data overview counts, notes/categories links, backup & restore, and clear-all-data.

### Notes
- One note per calendar date.
- Previous/next day navigation and a "Today" shortcut.
- Autosave on pause and explicit save.
- Delete confirmation.

### Categories
- Add, edit, and delete categories.
- Choose a color and icon for each category.
- When deleting a category that contains tasks, either move the tasks to another category or delete them together.
- Three starter categories are seeded on first launch: Home, Work / School, and Worship / Ibadah. No demo tasks or fake statistics are created.

### Reading Tracker
- Personal library with title, author, cover, total pages, category and status (**Planned**, **Currently Reading**, **Completed**, **Paused**).
- Cover images picked with the system file picker (SAF) and copied into app storage.
- Reading sessions store book, start/end page, date, duration and optional notes; pages read are calculated automatically.
- Sessions can be edited or deleted, and a book's current page is always derived from its session history rather than stored separately.
- Validation rejects future dates, non-positive page progress, out-of-range pages, overlapping pages, non-positive durations and exact duplicates.
- Book status follows the sessions: finishing the book marks it **Completed**, and restarting or resuming returns it to **Currently Reading**.
- Reading dashboard: currently reading books, pages today/week/month, total reading time, books completed, reading streak and consistency.
- Insights: 30-day pages chart, 53-week activity heatmap, average pages and duration per session, pages per hour, and goal progress.
- Daily, weekly and monthly page and minute goals with progress bars.
- Per-book notes tied to a page number, browsable by book.
- Tasks can optionally be linked to a book; logging a session for the session date completes the linked task.
- Every number is computed from stored sessions. No demo books or fabricated statistics are created.

### Reading Tracker entry points
- A reading card on the Home dashboard opens the tracker and shows today's pages and the current book.
- A reading card in Progress opens the same insights hub.
- A book card opens a detail screen with progress, sessions and notes.

### Reminders and alarms
- Two reminder kinds per task: **notification** (WorkManager) and **alarm** (AlarmManager).
- Notification reminders are inexact; alarm reminders use exact alarms when permitted and fall back to inexact `setAndAllowWhileIdle` when the exact-alarm permission is not granted.
- Alarm flow: full-screen `AlarmActivity` with **Dismiss**, **Done**, and **Snooze**; a foreground `AlarmService` with volume control, optional vibration, and configurable auto-stop.
- Snooze, dismiss and done all work from the ring screen and from notification actions.
- Stable `PendingIntent`s so repeat scheduling never leaks or duplicates intents.
- Missed alarms: if an alarm auto-stops or is released without being handled, a "Missed alarm" notification is posted.
- Completed or skipped occurrences never ring.
- Alarms and reminders are cancelled when tasks are deleted or disabled, and are rescheduled after reboot, time-zone changes, and app updates.
- Sound channels are created per sound key and unused channels are pruned on reschedule.

### Backup and restore
- SAF-based JSON backup export and import.
- The entire file is parsed and validated before any data is touched.
- Restore runs inside a single Room transaction and is atomic: a bad file leaves current data untouched.
- Subtasks, priorities, pauses and settings are included; older backups without them still import.
- Reminders and alarms are rescheduled after a successful restore.

## Permissions and platform behaviour

| Permission | Why | Notes |
| --- | --- | --- |
| `POST_NOTIFICATIONS` | Notifications and reminders | Runtime prompt on Android 13+. |
| `SCHEDULE_EXACT_ALARM` | Exact alarm delivery | User-granted on Android 12+; app falls back to inexact alarms when denied. `USE_EXACT_ALARM` is intentionally **not** declared. |
| `RECEIVE_BOOT_COMPLETED` | Reschedule after reboot | Also used for time/time-zone changes. |
| `VIBRATE` | Alarm/notification vibration | Normal permission. |
| `WAKE_LOCK` | Alarm playback / foreground work | Normal permission. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Ringing alarm service | Type required on Android 14+. |
| `USE_FULL_SCREEN_INTENT` | Lock-screen alarm screen | Android 14 restricts this; the app falls back to a high-priority notification with a full-screen intent when it cannot show the activity directly. |

### Android 12+ (API 31/32)
- Exact alarms need `SCHEDULE_EXACT_ALARM`. The app checks `AlarmManager.canScheduleExactAlarms()` and, if denied, schedules an inexact alarm and shows the exact-alarm status in Settings.
- Users can grant/revoke "Alarms & reminders" in system settings at any time; Settings links to that page.

### Android 13 (API 33)
- `POST_NOTIFICATIONS` is a runtime permission. If denied, the app still functions but reminders and the daily summary are silent.
- Per-app notification channels are used, so sounds can also be managed from system settings.

### Android 14 (API 34)
- Foreground service must declare a type (`mediaPlayback`).
- Full-screen intents may be restricted; the alarm activity still uses `showWhenLocked`/`turnScreenOn`, and a high-priority notification is the fallback.
- Exact alarms remain user-controlled through `SCHEDULE_EXACT_ALARM`.

### Battery advice
- Exact alarms are not affected by Doze, but some OEM skins (Xiaomi, Huawei, Samsung, OnePlus) aggressively kill background apps. If alarms do not fire, exclude DailyFlow from battery optimization and allow autostart.
- Notification reminders use WorkManager and can be delayed by Doze/battery savers. This is expected; use an Alarm reminder when exact timing matters.

## Tech stack

| Layer | Choice |
| --- | --- |
| Language | Java 17 |
| UI | XML layouts, Material Components 1.12 |
| Architecture | MVVM + Repository |
| Local database | Room 2.6.1 (SQLite), schema version 4 |
| Background work | WorkManager 2.9.0 (notifications, daily summary) |
| Alarms | AlarmManager + foreground service |
| Preferences | SharedPreferences |
| Min SDK | 26 (Android 8.0) |
| Target / compile SDK | 34 |
| Package | `com.dailyflow.app` |

No React Native, Flutter, WebView, backend, cloud database, or third-party chart library is used. The trend chart, weekday chart and heatmap are small custom `View`s.

## Project structure

```
app/src/main/java/com/dailyflow/app/
├── data/
│   ├── backup/           BackupCodec + BackupRepository (SAF import/export)
│   ├── dao/              Room DAOs (including SubtaskDao)
│   ├── database/         AppDatabase + migrations
│   ├── entity/           Category, Task, Subtask, TaskCompletion, DailyNote,
│   │                     ReadingBook, ReadingSession, ReadingNote, ReadingGoal
│   ├── model/            UI/aggregation models
│   ├── repository/       Category, Task, Note and Reading repositories
│   └── AppExecutors.java
├── reminders/            AlarmScheduler, AlarmSettings, AlarmService,
│                         AlarmReceiver, AlarmActionReceiver, AlarmActivity,
│                         NotificationHelper, NotificationSnoozeReceiver,
│                         ReminderScheduler, ReminderWorker, BootReceiver,
│                         DoneActionReceiver, SoundResolver, SoundPreview,
│                         DailySummaryScheduler, DailySummaryWorker
├── ui/
│   ├── adapters/         RecyclerView adapters
│   ├── alarm/            Full-screen alarm activity
│   ├── categories/       Category management screen
│   ├── common/           Shared task action dialogs
│   ├── home/             Home dashboard + quick-add bottom sheet
│   ├── main/             MainActivity + bottom navigation
│   ├── notes/            Daily notes screen
│   ├── profile/          Profile / settings screen
│   ├── progress/         Statistics screen + day detail
│   ├── reading/          Library, insights, goals, book editor/detail,
│   │                     session logger and note editor
│   └── tasks/            Task list + task editor
├── utils/                DateUtils, ScheduleEngine, ProgressCalculator,
│                         StatsEngine, ReadingStatsEngine, ThemeManager,
│                         IconUtils, UiUtils
├── viewmodel/            ViewModels for each screen
├── views/                TrendChartView, WeekdayChartView, HeatmapView,
│                         ReadingBarChartView
└── widget/               TodayWidgetProvider
```

## Data model

- **categories** — name, color, icon, timestamps.
- **tasks** — title, description, category, type, recurrence rule, start/due date, reminder, alarm/notification sound, priority, pausedUntil, favorite, status, archive flag.
- **subtasks** — title, done flag, sort order, `taskId` with `ON DELETE CASCADE`.
- **task_completions** — one row per `(taskId, date)` with a unique index. This is the source of truth for per-day status and history. Status includes `TODO`, `IN_PROGRESS`, `DONE`, and `SKIPPED`.
- **daily_notes** — one row per unique ISO date (`yyyy-MM-dd`).
- **reading_books** — title, author, cover path, total pages, category and status.
- **reading_sessions** — book, start/end page, pages read, duration, ISO date and optional note.
- **reading_notes** — book, page number, text and timestamps.
- **reading_goals** — period (`DAILY` / `WEEKLY` / `MONTHLY`) with page and minute targets.

Reading progress and all reading statistics are derived from `reading_sessions`; the book row never stores a current page. Reading tables cascade from book deletion. Tasks may carry an optional `readingBookId` link, but it is intentionally not a foreign key so a deleted book never blocks or deletes task history.

All dates are stored as ISO `yyyy-MM-dd` strings so lexicographic ordering matches calendar ordering. Foreign keys use `ON DELETE CASCADE` where appropriate. Recurrence changes only affect future scheduling; historical completion rows are never rewritten.

### Database versions
- **v1 → v2**: reminder type backfill.
- **v2 → v3**: adds `priority` and `pausedUntil` to tasks and creates the `subtasks` table. Both migrations are non-destructive and covered by `DatabaseMigrationTest`.
- **v3 → v4**: adds the reading tables (`reading_books`, `reading_sessions`, `reading_notes`, `reading_goals`) and a nullable `readingBookId` link on tasks. Existing tasks, completions, notes and categories are untouched.
- Exported schemas live in `app/schemas/`. The `4.json` schema is checked in.

## Building

### Requirements
- Android Studio (Ladybug or newer recommended)
- JDK 17
- Android SDK Platform 34 and Build Tools 34.0.0

### Android Studio
1. Open the `DailyFlow` folder as an existing project.
2. Let Gradle sync and download dependencies.
3. Select the `app` configuration and run on an emulator or device with Android 8.0+.

### Command line
The repository includes a Gradle wrapper. On Windows:

```powershell
.\gradlew.bat assembleDebug
```

On macOS/Linux:

```bash
./gradlew assembleDebug
```

The debug APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

If the SDK is not found automatically, create `local.properties` in the project root:

```properties
sdk.dir=C\:\\path\\to\\Android\\Sdk
```

`local.properties` is intentionally gitignored.

## Release build and signing

The `release` build type enables R8 minification and resource shrinking. ProGuard rules keep Room entities, reminders, the alarm UI, workers and the widget.

To produce a **signed** release APK, create `keystore.properties` in the project root (never commit it; it is gitignored):

```properties
storeFile=keystore/dailyflow-release.jks
storePassword=REPLACE_ME
keyAlias=dailyflow
keyPassword=REPLACE_ME
```

`storeFile` is resolved relative to the project root. Create the keystore first:

```bash
keytool -genkeypair -v -keystore keystore/dailyflow-release.jks \
  -alias dailyflow -keyalg RSA -keysize 2048 -validity 10000
```

Then build:

```powershell
.\gradlew.bat assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`. If `keystore.properties` is absent, the release build still compiles but the APK is unsigned, so no secrets are ever required in the repository. Keystores (`*.jks`, `*.keystore`) are gitignored.

## Tests

Unit tests (no device required):

```powershell
.\gradlew.bat testDebugUnitTest
```

Covered:
- `ScheduleEngine` recurrence rules, date bounds, normalization, and pause windows.
- `ProgressCalculator` daily/monthly aggregation, task grouping, filtering, historical status, sections, next-up and priority ordering.
- `DateUtils` ISO parsing, week/month ranges, time parsing.
- `ReminderScheduler` next-trigger calculation and skip conditions.
- `StatsEngine` streaks, habit ranking, category breakdown, weekday pattern and 7/30/90 trends.
- `ReadingStatsEngine` summaries, averages, pages per hour, streaks/consistency, 30-day chart, 53-week heatmap, goals and derived book progress.
- `BackupCodec` encode/decode/validation including subtasks, priority and pause fields, plus reading books/sessions/notes/goals and old backups without reading arrays.
- `MainActivityUiTest` (Robolectric) launches the app, opens the task editor from both Add targets, switches tabs, measures settings switches and screen hierarchies, checks the inline theme control, and opens the about and time-picker dialogs.
- `ReadingUiTest` (Robolectric) inflates the reading hub, switches its tabs, opens the book editor, measures the session editor, and checks that note/detail screens close safely without a book.

Instrumentation tests (device or emulator required):

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Covered:
- Room uniqueness constraints, cascade deletes, note uniqueness, category reassignment, date-range queries, historical completion preservation.
- `DatabaseMigrationTest` verifies the 1→2, 2→3 and 3→4 migrations keep rows, backfill defaults, create the subtasks table, and add the reading tables without touching existing tasks.
- Reading DAO behaviour is covered through the migration test and app-level smoke tests; a physical reading CRUD flow still needs a device pass.
- Main screen launch, bottom navigation, and FAB visibility.

## Manual phone test checklist

Run this on a real device, ideally one on Android 12, one on Android 13 and one on Android 14:

**Alarms**
- [ ] Create a task with an Alarm reminder one minute ahead; lock the screen. The full-screen alarm appears and rings.
- [ ] Tap **Snooze**; the alarm re-rings after the configured snooze time.
- [ ] Tap **Done**; the task is marked done and the alarm does not re-ring.
- [ ] Tap **Dismiss**; the alarm stops and the task is not completed.
- [ ] Complete a task before its alarm; no alarm rings for that date.
- [ ] Delete the task while an alarm is scheduled; the alarm is cancelled.
- [ ] Reboot the phone; scheduled alarms/reminders survive.
- [ ] Revoke "Alarms & reminders" in system settings; alarms fall back to inexact and Settings shows the status.
- [ ] Auto-stop: set auto-stop to 1 minute, leave the alarm ringing; it stops and posts a "Missed alarm" notification.

**Sounds**
- [ ] Change the default alarm sound and Test alarm to confirm it plays.
- [ ] Pick a custom audio file for a task; the permission survives a reboot and the sound plays.
- [ ] Set a sound to Silent; no sound is played but vibration/notification still follows settings.
- [ ] Preview plays for about five seconds and stops.

**Notifications**
- [ ] Grant and deny POST_NOTIFICATIONS on Android 13; reminders respect the choice.
- [ ] Notification **Done** and **Snooze** actions work without opening the app.
- [ ] Enable daily summary; it arrives at the default reminder time and does not duplicate.

**Today and tasks**
- [ ] Swipe a task right to complete and left to move to tomorrow; Undo restores it.
- [ ] Change a task to **Skipped**; it is neither done nor missed.
- [ ] Pause a habit for a week; it disappears from Today and returns after the pause.
- [ ] Add subtasks; progress shows "x of y steps".
- [ ] Quick add from the home input and from **More options**.
- [ ] Add the home-screen widget; it updates after completing tasks.

**Stats**
- [ ] Statistics match the tasks you actually completed (no demo numbers).
- [ ] 7/30/90 trend buttons change the chart and delta.
- [ ] Tap a calendar day; the detail dialog lists tasks and statuses.
- [ ] Habit ranking shows per-habit streaks.

**Reading Tracker**
- [ ] Add a book with a cover, total pages and category; it appears in the library with the chosen status.
- [ ] Log a session from the current page to a later page; the book progress and dashboard update immediately.
- [ ] Try an end page before the start, a future date, overlapping pages or a zero-minute session; each is rejected with a clear message.
- [ ] Edit and delete a session; progress recomputes from the remaining history.
- [ ] Finish a book; its status becomes Completed. Start a new session and it returns to Currently Reading.
- [ ] Add a per-book note with a page number and browse it from the book detail screen.
- [ ] Set daily/weekly/monthly page and minute goals; the progress bars and Home/Progress cards match the stored sessions.
- [ ] Link a task to a book, then log a session for that date; the linked task is marked done.
- [ ] Export and restore a backup containing books, sessions, notes, goals and task links.

**Backup / restore**
- [ ] Export a backup, clear all data, restore it; tasks, subtasks, notes, categories and settings return.
- [ ] Try to restore a malformed file; existing data is unchanged.

**Localization and layout**
- [ ] Switch the phone to Arabic; the UI is RTL, text is not clipped, and alarms/notifications use translated strings.
- [ ] Test small and large font sizes, landscape, dark mode and rotation on the main screens.

## Design system

| Token | Light | Dark |
| --- | --- | --- |
| Primary | `#258B55` | `#258B55` |
| Primary dark | `#176B40` | `#176B40` |
| Background | `#F8F9F8` | `#151A18` |
| Surface | `#FFFFFF` | `#202824` |
| Text primary | `#202522` | light on dark |
| Text secondary | `#7C8580` | muted light |
| Purple accent | `#9671C8` | `#9671C8` |
| Blue accent | `#6499D4` | `#6499D4` |
| Yellow accent | `#E8BD57` | `#E8BD57` |

Colors are exposed as semantic resources (`df_primary`, `df_surface`, `df_text_primary`, and so on) with `values-night` overrides. Status is always communicated with text or icons in addition to color. Touch targets are at least 48dp, interactive icons have content descriptions, and layouts use start/end instead of left/right for RTL.

## Privacy

- `android:allowBackup="false"` keeps app data off cloud backups.
- No network permission is requested.
- All task, note, category, completion, subtask and reading data stays in the local Room database.
- The user's own book covers are copied into app storage and referenced by local path. The JSON backup records the path, not the image bytes, so a cover may need to be re-picked after a full data wipe.
- There is no hardcoded default user name; the user sets their own name or it stays blank.
- Clearing app data from Profile removes tasks, completions, subtasks, notes, reminders, alarms, and notifications, then restores the three starter categories.

## Limitations

- Notification reminders are inexact by design (WorkManager). Alarms are exact only when the OS grants the exact-alarm permission.
- There is no cross-device sync; backup/restore is manual through a file.
- The app is phone-first. Layouts use scrolling and flexible sizing, but a dedicated tablet layout is not included.
- Full-screen alarm visibility on Android 14 depends on the system allowing full-screen intents; otherwise a high-priority notification is shown.
- Reading sessions cannot overlap the same page range twice; re-reading pages must be logged as a separate book or after the existing session is corrected, which keeps statistics unambiguous.
- Instrumentation tests compile in this workspace but require a connected device or emulator; the unit and Robolectric suites run without one.

## Web version (`index.html`)

A single self-contained file that mirrors the Android screens and stores everything in `localStorage`. No build step, server, or network access is needed.

- Dashboard, tasks, progress calendar, notes, categories, light/dark/system themes, and CSV backup/restore.
- Per-task reminder type: none, notification, or full-screen alarm.
- Six built-in sounds (Chime, Bell, Beep, Digital, Soft, Rise) synthesised with the Web Audio API, plus custom mp3/wav/ogg upload up to 1 MB.
- Alarm dialog with Dismiss, Done, and configurable Snooze (5/10/15 minutes); alarms respect recurrence and never repeat for the same task, date, and time.
- Settings for default alarm and notification sounds, snooze duration, volume, vibration, and a Test alarm.
- Backup includes the new reminder columns, the `##settings` section, and uploaded sounds; older backups without them still import.

**Web limitations:** alarms and notifications only run while the page stays open, audio starts after the first tap, and notification popups depend on the browser's permission state.

# DailyFlow - Actions and Roles

This document describes every action available in the current `com.dailyflow.app` build and the
actors (roles) that perform them. It reflects the code in `app/src/main`, the Room schema, the
manifest components, and the background reminder/alarm pipeline.

## 1. Role model

DailyFlow is a single-user, offline, local-first app. There is no sign-in, no account, no cloud
sync, and no role-based access control inside the app. "Roles" here are therefore actors and
system responsibilities, not permission levels.

| Role | Who it is | Responsibilities | Boundaries |
| --- | --- | --- | --- |
| **Local user (owner)** | The person using the device | Every interactive action: tasks, habits, reading, notes, categories, statistics, settings, backups, alarms | Sees only this device's data; cannot share or sync data from inside the app |
| **Android operating system** | The platform | Fires exact alarms and WorkManager jobs, displays notifications, enforces Do Not Disturb, battery optimisation, notification/exact-alarm/full-screen permissions, sends boot and clock-change broadcasts, mediates Storage Access Framework pickers | Can delay or suppress background work; the app cannot override OS policy |
| **Background app components** | Internal receivers, services and workers | Reschedule after boot/time changes, deliver notification reminders, ring exact alarms, re-deliver snoozed notifications, record Done from notifications, render the widget, send the optional daily summary | No UI except the alarm screen; no user interaction beyond notification actions |
| **External content providers** | System ringtone picker, file picker, document provider, launcher/widget host | Supply alarm/notification sounds, read/write backup files chosen by the user, host the home-screen widget | The app only accesses a file after the user picks it and (for sounds) grants persistable read access |

There are no separate admin, analyst, guest, or multi-user roles.

### 1.1 Permission-gated capabilities

These are not roles, but they gate actions. The app degrades gracefully instead of crashing.

| Capability | Needed for | When missing |
| --- | --- | --- |
| `POST_NOTIFICATIONS` (Android 13+) | Notification reminders, alarm notifications, daily summary, missed-alarm notice | The app asks when notifications are enabled; alarms/reminders cannot post until granted |
| `SCHEDULE_EXACT_ALARM` / `canScheduleExactAlarms()` (Android 12+) | Exact `AlarmManager` delivery for alarms | Falls back to inexact `setAndAllowWhileIdle`; the Profile row explains that timing may be late and opens the system settings page |
| Full-screen intent permission (Android 14+) | Alarm screen over the lock screen | Falls back to a high-importance heads-up notification with Done/Snooze/Dismiss actions |
| Persistable URI read permission | Custom sound selected from a file | Falls back to the default sound and reports the problem |
| `VIBRATE` | Vibration during alarms | Alarm rings silently without vibration |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Looping alarm playback in `AlarmService` | Alarms cannot keep playing; notification only |
| Do Not Disturb (system setting, not requested by the app) | Audible alarms/notifications under DND | The OS may silence or hide alerts; the app does not request DND access |

## 2. Automatic actions (system roles)

| Trigger | Component | Action |
| --- | --- | --- |
| Device boot | `BootReceiver` | Reschedules notification reminders, exact alarms, the daily summary, and refreshes the widget |
| App update (`MY_PACKAGE_REPLACED`) | `BootReceiver` | Same full reschedule as boot |
| Time or timezone change (`TIME_SET`, `TIMEZONE_CHANGED`) | `BootReceiver` | Recomputes and reschedules every future reminder/alarm |
| Reminder time reached (notification type) | `ReminderScheduler` / `ReminderWorker` | Verifies the task still exists, is scheduled that day, and is not done/skipped/paused; posts a notification with **Done** and **Snooze**; schedules the next recurring occurrence |
| Alarm time reached | `AlarmScheduler` -> `AlarmReceiver` | Validates task/date/status, starts `AlarmService` with a stable per-task/per-date request code; schedules the next occurrence for recurring tasks |
| Alarm service started | `AlarmService` | Plays the chosen sound in a loop with `USAGE_ALARM`, vibrates if enabled, posts a high-importance alarm notification with a full-screen intent when allowed, and starts the auto-stop timer |
| Alarm auto-stop timeout | `AlarmService` | Stops playback and posts a **missed alarm** notification |
| Notification **Done** | `DoneActionReceiver` | Writes the DONE completion for that date, cancels the notification, reschedules the next occurrence |
| Notification **Snooze** | `NotificationSnoozeReceiver` | Re-delivers the notification after the configured snooze delay |
| Alarm notification/buttons | `AlarmActionReceiver` | Done = write completion and stop; Snooze = reschedule an exact snooze alarm; Dismiss = stop sound only |
| Task, completion, category, or reminder change | `TaskRepository` | Persists off the main thread, reschedules or cancels reminders/alarms, refreshes the widget |
| Reading session saved | `ReadingRepository` | Recalculates book progress and may switch the book to Completed; marks tasks linked to that book done for the session date |
| Widget host update | `TodayWidgetProvider` | Reads today's data off the main thread and shows percentage, done/total, and up to three unfinished tasks |
| Daily summary time (if enabled) | `DailySummaryScheduler` / `DailySummaryWorker` | Posts one recap notification at the default reminder time |

## 3. User actions

### 3.1 App shell and navigation

| Action | Description |
| --- | --- |
| Switch tab | Bottom navigation opens **Home**, **Tasks**, **Progress**, or **Profile**; fragments are reused so state is kept |
| Add task | The centre `+` button or the floating action button opens the full task editor for a new task |
| Open task editor | Tapping a task row opens the editor for that task |
| Back | Toolbar back/gesture closes editors and detail screens; at a root tab it follows normal Android back behaviour |
| Open app from widget | Tapping any text on the home-screen widget opens DailyFlow |

### 3.2 Home / Today

| Action | Description |
| --- | --- |
| Read greeting | Time-aware greeting, today's date, and motivation; a new install greets without a name until one is set |
| View today's progress | Percentage, done/in-progress/to-do counts, and a progress bar |
| Open full progress | Tapping the progress card switches to **Progress** |
| Use the Next up card | Shows the next unfinished scheduled task and its time; tap opens the editor, the Done button completes it for today, long-press opens delete confirmation |
| See grouped tasks | Today's rows are split into **Overdue**, **Morning**, **Afternoon**, **Evening**, and **Anytime**, with the existing sort inside each group |
| Quick add inline | Type a title and press Done/send to create a one-time task for today in the first category; with no categories, the full editor opens instead |
| Open quick-capture sheet | The add/more control on the quick-add row opens a bottom sheet with title, category, optional time, and priority |
| Complete a task | Tapping the status circle toggles DONE / TODO for that date |
| Toggle favorite | Tapping the star adds/removes the task from favorites |
| Use the task menu | The overflow menu offers edit, status changes, skip, pause/resume, favorite, change category, and delete |
| Swipe tasks | Swipe right = **Done**; swipe left = **Move to tomorrow**; both show an **Undo** snackbar where applicable |
| See reminders | The reminders control lists today's upcoming reminder times |
| Open today's note | The daily-notes shortcut opens `NotesActivity` on today's date |
| Open categories | **See all** opens the category management screen |
| Open reading | The reading card shows the current book, pages today, and streak; tapping it opens the Reading dashboard |

### 3.3 Tasks

| Action | Description |
| --- | --- |
| Search | Opens a search field; filters by title and description as you type |
| Filter | Chips switch between **All**, **To do**, **In progress**, and **Done** |
| Favorites-only | The overflow menu toggles a favorites-only view |
| Manage categories | The overflow menu opens category management |
| Collapse groups | Category headers collapse and expand their rows without losing scroll state |
| Edit a task | Tap the row; the editor opens with saved values |
| Change status | The status control toggles done; the overflow menu also sets To do or In progress |
| Favorite | The star toggles the favorite flag |
| Skip today | Available when the task is scheduled today; writes SKIPPED for that date, so the day is excluded from statistics |
| Pause / resume habit | Recurring tasks can be paused for one week, one month, or indefinitely, and resumed later; paused days do not count as missed |
| Move category | Pick another category from the dialog |
| Delete | Overflow menu or long-press; asks for confirmation; completions and subtasks cascade |
| Swipe | Right = Done, left = Move to tomorrow, with Undo where applicable |
| Add task | FAB or empty-state button opens the editor |

Task state actions have these effects:

| State action | Completion row written | Reminder effect | Statistics effect |
| --- | --- | --- | --- |
| Done | `DONE` for that date, with `completedAt` | Cancelled; next recurring occurrence scheduled | Counts as completed |
| In progress | `IN_PROGRESS` for that date | Left scheduled unless the task becomes done | Counts as scheduled but not done |
| Back to To do | `TODO` for that date | Rescheduled if the task has a reminder | Counts as scheduled but not done |
| Skip today | `SKIPPED` for that date | Cancelled for that date | Excluded (neither done nor missed) |
| Move to tomorrow | Recurring task gets `SKIPPED`; one-time task moves its start date to tomorrow | Rescheduled | Recurring day excluded; one-time task moves |
| Pause habit | Pause marker on the task | Cancelled while paused | Paused days excluded |
| Delete | Completion rows cascade-deleted | Cancelled | History removed with the task |

### 3.4 Task editor

| Action | Description |
| --- | --- |
| Create / edit | Toolbar title switches between New task and Edit task |
| Enter title | Required; validation blocks saving when empty |
| Enter description | Optional free text |
| Choose category | Dropdown of existing categories |
| Link a book | Optional reading-book link; logging a session for that book can complete linked tasks |
| Choose type | One-time or recurring |
| Pick start date | Date picker; due date cannot precede the start |
| Pick due date | Optional, with a clear button |
| Set reminder | Reminder type None / Notification / Alarm |
| Pick reminder time | Required whenever the reminder type is not None |
| Pick sound | Matching alarm or notification sound: use default, built-in/system sounds, choose an audio file, or open the full ringtone picker; a short preview plays |
| Choose repeat rule | Does not repeat, every day, weekdays, weekends, specific days, or weekly |
| Pick weekdays | Chips appear for specific-day rules; at least one day is required |
| Set priority | Low, Normal, or High |
| Manage subtasks | Add a step, check/uncheck it, remove it; empty rows are ignored on save |
| Favorite | Switch adds the task to favorites |
| Save | Validates, persists off the main thread, reschedules reminders/alarms, and closes with a confirmation |
| Delete | Available for an existing task from the toolbar; confirmation required |
| Cancel | Leaves without saving |

### 3.5 Quick-capture bottom sheet

| Action | Description |
| --- | --- |
| Enter title | Required |
| Choose category | Dropdown; defaults to the first category |
| Choose time | Optional time chip; can be cleared |
| Choose priority | Low / Normal / High segmented control |
| Add | Creates a one-time task for today in the selected category with the chosen time and priority |

### 3.6 Progress and statistics

All figures are computed from stored tasks and completion rows; nothing is estimated or seeded.

| Action | Description |
| --- | --- |
| Browse months | Previous/next month arrows; **Today** returns to the current month |
| Read month stats | Completion percentage, message, completed/in-progress/to-do counts, best day, weekly summary, and monthly average |
| Open a day | Tap a calendar day or heatmap cell to see that day's tasks with done / in-progress / skipped / to-do labels |
| Switch trend period | 7, 30, or 90 days on the trend chart |
| Read trend delta | Up/down points versus the previous equal-length period; shows an empty message when both periods have no data |
| Read streaks | Current streak, best streak, and perfect-day count |
| Read weekday chart | Completion by weekday over the last eight weeks |
| Read heatmap | Twelve-week consistency map; future cells and days with no scheduled tasks are visually neutral |
| Read category bars | Done/scheduled percentage per category over the last 30 days, using category colours |
| Read habit ranking | Completion rate and current streak per recurring task in the selected period |
| Open reading summary | The reading card opens the Reading dashboard |
| Empty states | Helpful text appears instead of a chart when there is no data |

### 3.7 Reading tracker

| Action | Description |
| --- | --- |
| Switch tabs | Library, Insights, Goals |
| Add a book | Toolbar action, FAB, or empty-state button |
| Edit a book | Open the book, then Edit |
| Delete a book | Book detail menu, with confirmation; sessions and notes cascade |
| Set book fields | Title (required), author, shelf/category, total pages, starting page, status (Planned / Reading / Completed / Paused) |
| Choose a cover | Pick an image or remove the existing cover |
| Open a book | Tap a library row to see progress, session count, notes, and actions |
| Log a session | Date, start page, end page, duration in minutes, optional notes; pages read are calculated; validation covers page order, page bounds, future dates, duplicates, overlaps, and duration |
| Edit or delete a session | Tap a session or its delete control; deleting recalculates book progress |
| Add a note | Page (optional) and note text; validation covers empty text and page bounds |
| Edit or delete a note | Tap a note or its delete control |
| Set goals | Daily, weekly, and monthly targets in pages or minutes; save each period |
| Read insights | Today/week/month/year pages and time, totals, averages, pages per hour, 30-day consistency, best streak, yearly heatmap, and a 30-day bar chart |

### 3.8 Daily notes

| Action | Description |
| --- | --- |
| Open today's note | Home shortcut or Notes screen |
| Navigate dates | Previous/next day and a **Today** shortcut |
| Write | Free-text note for the selected ISO date |
| Autosave | Saves on pause when the text changed |
| Save | Explicit save button with saved/saving status |
| Delete | Confirmation dialog; removes that date's note |

### 3.9 Categories

| Action | Description |
| --- | --- |
| Browse categories | List with task counts and icons |
| Add category | FAB opens the editor |
| Edit category | Tap the row or the edit control |
| Pick name, colour, icon | Validation: name required, no duplicate name |
| Delete category | Confirmation; if active tasks exist, choose **move tasks to another category** or **delete tasks too** |
| Protect the last category | Deleting the final category is blocked |

### 3.10 Profile and settings

| Action | Description |
| --- | --- |
| Edit display name | Dialog updates the greeting, profile name, and initials; empty means the generic greeting |
| Choose theme | Light, Dark, or System; applied immediately and persisted |
| Toggle notifications | Master switch for reminders and summaries; enabling requests notification permission on Android 13+ |
| Set default reminder time | Used by new reminder defaults and the daily summary |
| Default alarm sound | Ringtone picker (alarm type), built-in choices, custom audio file, preview |
| Default notification sound | Same picker with notification type |
| Alarm volume | 25%, 50%, 75%, or 100% of the alarm stream |
| Auto-stop | Off, 1, 5, 10, or 15 minutes |
| Snooze duration | 1, 3, 5, 10, 15, or 30 minutes |
| Full-screen alarms | Switch; allows the alarm screen over the lock screen when the OS permits |
| Vibrate | Switch for alarm vibration |
| Daily summary | Off by default; one recap at the default reminder time |
| Exact-alarm status | Android 12+ row showing whether exact alarms are allowed; opens the system request screen |
| Test alarm | Plays a preview of the default alarm sound and shows an explanation |
| Data overview | Task, category, and note counts |
| Open notes / categories | Shortcuts from Profile |
| Export backup | JSON file through the system create-document picker |
| Export CSV | Zip of one CSV per table through the create-document picker |
| Import backup | Open-document picker, validation, summary, replace confirmation, atomic restore |
| Clear app data | Confirmation; deletes tasks, completions, subtasks, notes, categories, and reading data, reseeds the three starter categories, and keeps preferences |
| About | Version and privacy note |

### 3.11 Reminders and alarms

| Action | Description |
| --- | --- |
| Receive a notification reminder | Notification shows the task and offers **Done** and **Snooze** |
| Snooze a notification | Re-delivers after the configured snooze duration |
| Mark done from notification | Writes the completion for that date and cancels the reminder |
| Receive an alarm | Exact alarm starts the foreground alarm service, loops the chosen sound, vibrates if enabled, and shows the alarm screen when allowed |
| Alarm Done | Writes the completion and stops the alarm |
| Alarm Snooze | Schedules an exact snooze alarm after the configured minutes and stops the current alarm |
| Alarm Dismiss | Stops the sound only; does not mark the task done |
| Alarm auto-stop | After the configured minutes, stops and posts a missed-alarm notification |
| Never alert for completed work | Already done or skipped dates are not alerted |
| Reschedule after changes | Delete, archive, completion, time change, or reminder-type change cancels/re-arms the relevant reminder |
| Reschedule after reboot/update/time change | Boot receiver restores future reminders and alarms |

### 3.12 Backup, restore, and data reset

| Action | Description |
| --- | --- |
| Export JSON | One file with `schemaVersion`, `exportedAt`, categories, tasks, subtasks, completions, notes, reading books/sessions/notes/goals, and settings |
| Export CSV | One zip containing `categories.csv`, `tasks.csv`, `completions.csv`, `notes.csv`, `reading_books.csv`, `reading_sessions.csv`, `reading_notes.csv`, `reading_goals.csv`, and `settings.csv`, UTF-8 with BOM |
| Import | Validates the whole file before touching data, rejects corrupt/wrong-app/unsupported-schema files with a clear message, shows counts, asks for confirmation, then replaces data in one Room transaction |
| Rollback safety | If any part of the import fails, the previous data remains intact |
| Post-import | Applies settings, reschedules reminders/alarms, and refreshes the widget |
| Clear all data | Irreversible after confirmation; preferences remain; starter categories return |

### 3.13 Home-screen widget

| Action | Description |
| --- | --- |
| View today | Shows today's completion percentage, done/total summary, and up to three unfinished task titles |
| Open app | Tapping the widget opens DailyFlow |
| Auto-refresh | Refreshes after task/status/completion changes and on widget updates |

## 4. Responsibility matrix

| Capability area | Local user | Android OS | Background components | External providers |
| --- | --- | --- | --- | --- |
| Create/edit/delete tasks and habits | Yes | - | Persist and reschedule | - |
| Change status, skip, pause, move to tomorrow | Yes | - | Persist, refresh widget, reschedule | - |
| Manage categories | Yes | - | Persist cascade/move | - |
| Notes and reading data | Yes | - | Persist aggregates | - |
| View statistics | Yes | - | Compute from stored rows | - |
| Themes, sounds, snooze, alarm settings | Yes | Enforces stream/DND policy | Store and apply | Supplies ringtones/files |
| Notification reminders | Enables and schedules | Displays or suppresses | Worker + notification actions | - |
| Exact alarms | Enables and schedules | Fires or restricts exact alarms | Alarm service/activity | - |
| Backup export/import | Picks file and confirms | Mediates SAF | Serialise/validate/restore | Reads/writes chosen file |
| Clear data | Confirms | - | Deletes and reseeds | - |
| Widget | Places widget | Hosts widget | Renders data | - |

## 5. Boundaries and honest limitations

- Data is local to one device and one Android user profile. There is no account, sharing, or sync role.
- Import replaces data by design; there is no in-app merge or conflict resolution.
- Reminder delivery can be delayed by Doze, battery optimisation, and OEM task killers. The app
  offers exact alarms but cannot bypass the OS.
- Alarm sound playback, lock-screen display, full-screen intent behaviour, vibration, and
  persistence of custom sound access across reboot require verification on a physical device.
  A passing build does not prove those behaviours.
- The app requests no network permission and performs no analytics.

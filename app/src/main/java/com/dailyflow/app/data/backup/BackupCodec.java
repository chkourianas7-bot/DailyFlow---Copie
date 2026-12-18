package com.dailyflow.app.data.backup;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ScheduleEngine;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Encodes and decodes the JSON backup format. Parsing validates the whole file
 * before anything touches the database, so a corrupt file can never leave the app
 * half-imported.
 */
public final class BackupCodec {

    public static final int SCHEMA_VERSION = 1;
    public static final String APP_ID = "DailyFlow";

    private BackupCodec() {
    }

    public static String toJson(BackupData data) throws BackupException {
        try {
            JSONObject root = new JSONObject();
            root.put("app", APP_ID);
            root.put("schemaVersion", data.schemaVersion);
            root.put("exportedAt", data.exportedAt);

            JSONObject settings = new JSONObject();
            for (Map.Entry<String, String> entry : data.settings.entrySet()) {
                settings.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
            }
            root.put("settings", settings);

            JSONArray categories = new JSONArray();
            for (CategoryEntity category : data.categories) {
                JSONObject item = new JSONObject();
                item.put("id", category.id);
                item.put("name", category.name);
                item.put("color", category.color);
                item.put("icon", category.icon);
                item.put("createdAt", category.createdAt);
                categories.put(item);
            }
            root.put("categories", categories);

            JSONArray taskGroups = new JSONArray();
            for (TaskGroupEntity group : data.taskGroups) {
                JSONObject item = new JSONObject();
                item.put("id", group.id);
                item.put("name", group.name);
                item.put("color", group.color);
                item.put("icon", group.icon);
                item.put("position", group.position);
                item.put("createdAt", group.createdAt);
                taskGroups.put(item);
            }
            root.put("taskGroups", taskGroups);

            JSONArray tasks = new JSONArray();
            for (TaskEntity task : data.tasks) {
                JSONObject item = new JSONObject();
                item.put("id", task.id);
                item.put("categoryId", task.categoryId);
                item.put("title", task.title);
                item.put("description", task.description);
                item.put("taskType", task.taskType);
                item.put("status", task.status);
                item.put("repeatRule", task.repeatRule);
                item.put("reminderEnabled", task.reminderEnabled);
                item.put("reminderTime", task.reminderTime == null ? "" : task.reminderTime);
                item.put("reminderType", task.reminderType);
                item.put("alarmSound", task.alarmSound);
                item.put("notificationSound", task.notificationSound);
                item.put("startDate", task.startDate);
                item.put("dueDate", task.dueDate == null ? "" : task.dueDate);
                item.put("priority", task.priority);
                item.put("pausedUntil", task.pausedUntil == null ? "" : task.pausedUntil);
                item.put("readingBookId", task.readingBookId);
                item.put("groupId", task.groupId == null ? 0 : task.groupId);
                item.put("isFavorite", task.isFavorite);
                item.put("isArchived", task.isArchived);
                item.put("createdAt", task.createdAt);
                tasks.put(item);
            }
            root.put("tasks", tasks);

            JSONArray completions = new JSONArray();
            for (TaskCompletionEntity completion : data.completions) {
                JSONObject item = new JSONObject();
                item.put("id", completion.id);
                item.put("taskId", completion.taskId);
                item.put("date", completion.date);
                item.put("status", completion.status);
                item.put("completedAt", completion.completedAt);
                completions.put(item);
            }
            root.put("completions", completions);

            JSONArray notes = new JSONArray();
            for (DailyNoteEntity note : data.notes) {
                JSONObject item = new JSONObject();
                item.put("id", note.id);
                item.put("date", note.date);
                item.put("content", note.content);
                item.put("updatedAt", note.updatedAt);
                notes.put(item);
            }
            root.put("notes", notes);

            JSONArray subtasks = new JSONArray();
            for (SubtaskEntity subtask : data.subtasks) {
                JSONObject item = new JSONObject();
                item.put("id", subtask.id);
                item.put("taskId", subtask.taskId);
                item.put("title", subtask.title);
                item.put("isDone", subtask.isDone);
                item.put("sortOrder", subtask.sortOrder);
                subtasks.put(item);
            }
            root.put("subtasks", subtasks);

            JSONArray readingBooks = new JSONArray();
            for (ReadingBookEntity book : data.readingBooks) {
                JSONObject item = new JSONObject();
                item.put("id", book.id);
                item.put("title", book.title);
                item.put("author", book.author);
                item.put("category", book.category);
                item.put("coverUri", book.coverUri);
                item.put("totalPages", book.totalPages);
                item.put("startPage", book.startPage);
                item.put("status", book.status);
                item.put("createdAt", book.createdAt);
                item.put("updatedAt", book.updatedAt);
                readingBooks.put(item);
            }
            root.put("readingBooks", readingBooks);

            JSONArray readingSessions = new JSONArray();
            for (ReadingSessionEntity session : data.readingSessions) {
                JSONObject item = new JSONObject();
                item.put("id", session.id);
                item.put("bookId", session.bookId);
                item.put("date", session.date);
                item.put("startPage", session.startPage);
                item.put("endPage", session.endPage);
                item.put("pagesRead", session.pagesRead);
                item.put("durationMinutes", session.durationMinutes);
                item.put("notes", session.notes);
                item.put("createdAt", session.createdAt);
                readingSessions.put(item);
            }
            root.put("readingSessions", readingSessions);

            JSONArray readingNotes = new JSONArray();
            for (ReadingNoteEntity note : data.readingNotes) {
                JSONObject item = new JSONObject();
                item.put("id", note.id);
                item.put("bookId", note.bookId);
                item.put("pageNumber", note.pageNumber);
                item.put("content", note.content);
                item.put("createdAt", note.createdAt);
                item.put("updatedAt", note.updatedAt);
                readingNotes.put(item);
            }
            root.put("readingNotes", readingNotes);

            JSONArray readingGoals = new JSONArray();
            for (ReadingGoalEntity goal : data.readingGoals) {
                JSONObject item = new JSONObject();
                item.put("id", goal.id);
                item.put("period", goal.period);
                item.put("targetPages", goal.targetPages);
                item.put("targetMinutes", goal.targetMinutes);
                item.put("updatedAt", goal.updatedAt);
                readingGoals.put(item);
            }
            root.put("readingGoals", readingGoals);

            return root.toString(2);
        } catch (JSONException exception) {
            throw new BackupException("The backup could not be written.", exception);
        }
    }

    public static BackupData fromJson(String json) throws BackupException {
        if (json == null || json.trim().isEmpty()) {
            throw new BackupException("The selected file is empty.");
        }
        JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (JSONException exception) {
            throw new BackupException("This file is not a valid DailyFlow backup.", exception);
        }

        if (!APP_ID.equals(root.optString("app", ""))) {
            throw new BackupException("This file is not a DailyFlow backup.");
        }
        int version = root.optInt("schemaVersion", -1);
        if (version < 0) {
            throw new BackupException("The backup has no format version.");
        }
        if (version > SCHEMA_VERSION) {
            throw new BackupException(
                    "This backup was made by a newer DailyFlow version. Update the app first.");
        }
        if (version < SCHEMA_VERSION) {
            throw new BackupException(
                    "This backup uses an old format that this version cannot restore.");
        }

        BackupData data = new BackupData();
        data.schemaVersion = version;
        data.exportedAt = root.optString("exportedAt", "");

        JSONObject settings = root.optJSONObject("settings");
        if (settings != null) {
            java.util.Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                data.settings.put(key, settings.optString(key, ""));
            }
        }

        JSONArray categories = root.optJSONArray("categories");
        JSONArray tasks = root.optJSONArray("tasks");
        JSONArray completions = root.optJSONArray("completions");
        JSONArray notes = root.optJSONArray("notes");
        if (categories == null || tasks == null || completions == null || notes == null) {
            throw new BackupException("The backup is incomplete: one or more tables are missing.");
        }

        Set<Long> categoryIds = new HashSet<>();
        for (int i = 0; i < categories.length(); i++) {
            JSONObject item = objectAt(categories, i);
            CategoryEntity category = new CategoryEntity();
            category.id = item.optLong("id", 0);
            category.name = item.optString("name", "").trim();
            category.color = item.optString("color", "#258B55");
            category.icon = item.optString("icon", "category");
            category.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());
            if (category.id <= 0) {
                throw new BackupException("A category has an invalid id.");
            }
            if (!categoryIds.add(category.id)) {
                throw new BackupException("The backup contains duplicate categories.");
            }
            if (category.name.isEmpty()) {
                throw new BackupException("A category has no name.");
            }
            if (!category.color.matches("#[0-9a-fA-F]{6}")) {
                throw new BackupException("A category has an invalid color: " + category.color);
            }
            data.categories.add(category);
        }
        if (data.categories.isEmpty()) {
            throw new BackupException("The backup contains no categories.");
        }

        Set<Long> groupIds = new HashSet<>();
        JSONArray taskGroups = root.optJSONArray("taskGroups");
        if (taskGroups != null) {
            for (int i = 0; i < taskGroups.length(); i++) {
                JSONObject item = objectAt(taskGroups, i);
                TaskGroupEntity group = new TaskGroupEntity();
                group.id = item.optLong("id", 0);
                group.name = item.optString("name", "").trim();
                group.color = item.optString("color", "#2F6B4F");
                group.icon = item.optString("icon", "group");
                group.position = item.optInt("position", 0);
                group.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());
                if (group.id <= 0) {
                    throw new BackupException("A group has an invalid id.");
                }
                if (!groupIds.add(group.id)) {
                    throw new BackupException("The backup contains duplicate groups.");
                }
                if (group.name.isEmpty()) {
                    throw new BackupException("A group has no name.");
                }
                if (!group.color.matches("#[0-9a-fA-F]{6}")) {
                    throw new BackupException("A group has an invalid color: " + group.color);
                }
                data.taskGroups.add(group);
            }
        }

        Set<Long> readingBookIds = new HashSet<>();
        JSONArray readingBooks = root.optJSONArray("readingBooks");
        if (readingBooks != null) {
            for (int i = 0; i < readingBooks.length(); i++) {
                JSONObject item = objectAt(readingBooks, i);
                ReadingBookEntity book = new ReadingBookEntity();
                book.id = item.optLong("id", 0);
                book.title = item.optString("title", "").trim();
                book.author = item.optString("author", "");
                book.category = item.optString("category", "");
                book.coverUri = item.optString("coverUri", "");
                book.totalPages = item.optInt("totalPages", 0);
                book.startPage = item.optInt("startPage", 0);
                book.status = item.optString("status", ReadingBookEntity.STATUS_PLANNED);
                book.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());
                book.updatedAt = item.optString("updatedAt", book.createdAt);
                if (book.id <= 0) {
                    throw new BackupException("A book has an invalid id.");
                }
                if (!readingBookIds.add(book.id)) {
                    throw new BackupException("The backup contains duplicate books.");
                }
                if (book.title.isEmpty()) {
                    throw new BackupException("A book has no title.");
                }
                if (!isReadingStatus(book.status)) {
                    throw new BackupException("A book has an invalid status.");
                }
                if (book.totalPages < 0 || book.startPage < 0
                        || (book.totalPages > 0 && book.startPage > book.totalPages)) {
                    throw new BackupException("A book has invalid page numbers.");
                }
                data.readingBooks.add(book);
            }
        }

        Set<Long> taskIds = new HashSet<>();
        for (int i = 0; i < tasks.length(); i++) {
            TaskEntity task = readTask(objectAt(tasks, i), categoryIds,
                    readingBookIds, groupIds);
            if (!taskIds.add(task.id)) {
                throw new BackupException("The backup contains duplicate tasks.");
            }
            data.tasks.add(task);
        }

        Set<String> completionKeys = new HashSet<>();
        for (int i = 0; i < completions.length(); i++) {
            JSONObject item = objectAt(completions, i);
            TaskCompletionEntity completion = new TaskCompletionEntity();
            completion.id = item.optLong("id", 0);
            completion.taskId = item.optLong("taskId", 0);
            completion.date = item.optString("date", "");
            completion.status = item.optString("status", TaskEntity.STATUS_TODO);
            completion.completedAt = item.optString("completedAt", "");
            if (!taskIds.contains(completion.taskId)) {
                throw new BackupException("A completion refers to a missing task.");
            }
            LocalDate date = DateUtils.parseDate(completion.date);
            if (date == null) {
                throw new BackupException("A completion has an invalid date: " + completion.date);
            }
            if (!isKnownStatus(completion.status)) {
                throw new BackupException("A completion has an invalid status.");
            }
            if (!completionKeys.add(completion.taskId + "|" + completion.date)) {
                throw new BackupException("The backup has two completions for the same task and day.");
            }
            data.completions.add(completion);
        }

        Set<String> noteDates = new HashSet<>();
        for (int i = 0; i < notes.length(); i++) {
            JSONObject item = objectAt(notes, i);
            DailyNoteEntity note = new DailyNoteEntity();
            note.id = item.optLong("id", 0);
            note.date = item.optString("date", "");
            note.content = item.optString("content", "");
            note.updatedAt = item.optString("updatedAt", DateUtils.nowIsoDateTime());
            if (DateUtils.parseDate(note.date) == null) {
                throw new BackupException("A note has an invalid date: " + note.date);
            }
            if (!noteDates.add(note.date)) {
                throw new BackupException("The backup has two notes for the same day.");
            }
            if (note.content.trim().isEmpty()) {
                throw new BackupException("A note in the backup is empty.");
            }
            data.notes.add(note);
        }

        JSONArray subtasks = root.optJSONArray("subtasks");
        if (subtasks != null) {
            Set<Long> subtaskIds = new HashSet<>();
            for (int i = 0; i < subtasks.length(); i++) {
                JSONObject item = objectAt(subtasks, i);
                SubtaskEntity subtask = new SubtaskEntity();
                subtask.id = item.optLong("id", 0);
                subtask.taskId = item.optLong("taskId", 0);
                subtask.title = item.optString("title", "").trim();
                subtask.isDone = item.optBoolean("isDone", false);
                subtask.sortOrder = item.optInt("sortOrder", i);
                if (!taskIds.contains(subtask.taskId)) {
                    throw new BackupException("A subtask refers to a missing task.");
                }
                if (subtask.title.isEmpty()) {
                    throw new BackupException("A subtask is empty.");
                }
                if (subtask.id > 0 && !subtaskIds.add(subtask.id)) {
                    throw new BackupException("The backup contains duplicate subtasks.");
                }
                data.subtasks.add(subtask);
            }
        }
        JSONArray readingSessions = root.optJSONArray("readingSessions");
        if (readingSessions != null) {
            Set<Long> sessionIds = new HashSet<>();
            for (int i = 0; i < readingSessions.length(); i++) {
                JSONObject item = objectAt(readingSessions, i);
                ReadingSessionEntity session = new ReadingSessionEntity();
                session.id = item.optLong("id", 0);
                session.bookId = item.optLong("bookId", 0);
                session.date = item.optString("date", "");
                session.startPage = item.optInt("startPage", 0);
                session.endPage = item.optInt("endPage", 0);
                session.durationMinutes = item.optInt("durationMinutes", 0);
                session.notes = item.optString("notes", "");
                session.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());
                if (!readingBookIds.contains(session.bookId)) {
                    throw new BackupException("A reading session refers to a missing book.");
                }
                if (DateUtils.parseDate(session.date) == null) {
                    throw new BackupException("A reading session has an invalid date.");
                }
                if (session.startPage < 0 || session.endPage < session.startPage
                        || session.durationMinutes < 0) {
                    throw new BackupException("A reading session has invalid progress.");
                }
                if (session.id > 0 && !sessionIds.add(session.id)) {
                    throw new BackupException("The backup contains duplicate reading sessions.");
                }
                session.pagesRead = session.endPage - session.startPage;
                data.readingSessions.add(session);
            }
        }

        JSONArray readingNotes = root.optJSONArray("readingNotes");
        if (readingNotes != null) {
            Set<Long> readingNoteIds = new HashSet<>();
            for (int i = 0; i < readingNotes.length(); i++) {
                JSONObject item = objectAt(readingNotes, i);
                ReadingNoteEntity note = new ReadingNoteEntity();
                note.id = item.optLong("id", 0);
                note.bookId = item.optLong("bookId", 0);
                note.pageNumber = item.optInt("pageNumber", 0);
                note.content = item.optString("content", "").trim();
                note.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());
                note.updatedAt = item.optString("updatedAt", note.createdAt);
                if (!readingBookIds.contains(note.bookId)) {
                    throw new BackupException("A reading note refers to a missing book.");
                }
                if (note.pageNumber < 0) {
                    throw new BackupException("A reading note has an invalid page.");
                }
                if (note.content.isEmpty()) {
                    throw new BackupException("A reading note is empty.");
                }
                if (note.id > 0 && !readingNoteIds.add(note.id)) {
                    throw new BackupException("The backup contains duplicate reading notes.");
                }
                data.readingNotes.add(note);
            }
        }

        JSONArray readingGoals = root.optJSONArray("readingGoals");
        if (readingGoals != null) {
            Set<String> periods = new HashSet<>();
            for (int i = 0; i < readingGoals.length(); i++) {
                JSONObject item = objectAt(readingGoals, i);
                ReadingGoalEntity goal = new ReadingGoalEntity();
                goal.id = item.optLong("id", 0);
                goal.period = item.optString("period", "");
                goal.targetPages = item.optInt("targetPages", 0);
                goal.targetMinutes = item.optInt("targetMinutes", 0);
                goal.updatedAt = item.optString("updatedAt", DateUtils.nowIsoDateTime());
                if (!isGoalPeriod(goal.period)) {
                    throw new BackupException("A reading goal has an invalid period.");
                }
                if (goal.targetPages < 0 || goal.targetMinutes < 0) {
                    throw new BackupException("A reading goal has an invalid target.");
                }
                if (!periods.add(goal.period)) {
                    throw new BackupException("The backup has duplicate reading goals.");
                }
                data.readingGoals.add(goal);
            }
        }
        return data;
    }

    private static JSONObject objectAt(JSONArray array, int index) throws BackupException {
        JSONObject item = array.optJSONObject(index);
        if (item == null) {
            throw new BackupException("The backup contains a malformed row.");
        }
        return item;
    }

    private static TaskEntity readTask(JSONObject item, Set<Long> categoryIds,
                                       Set<Long> readingBookIds, Set<Long> groupIds)
            throws BackupException {
        TaskEntity task = new TaskEntity();
        task.id = item.optLong("id", 0);
        task.categoryId = item.optLong("categoryId", 0);
        task.title = item.optString("title", "").trim();
        long groupId = item.optLong("groupId", 0);
        task.groupId = groupId > 0 ? groupId : null;
        task.readingBookId = item.optLong("readingBookId", 0);
        task.description = item.optString("description", "");
        task.taskType = item.optString("taskType", TaskEntity.TYPE_ONE_TIME);
        task.status = item.optString("status", TaskEntity.STATUS_TODO);
        task.repeatRule = item.optString("repeatRule", ScheduleEngine.RULE_NONE);
        task.reminderEnabled = item.optBoolean("reminderEnabled", false);
        task.reminderTime = item.optString("reminderTime", "");
        task.reminderType = item.optString("reminderType",
                task.reminderEnabled ? TaskEntity.REMINDER_NOTIFICATION : TaskEntity.REMINDER_NONE);
        task.alarmSound = item.optString("alarmSound", "");
        task.notificationSound = item.optString("notificationSound", "");
        task.startDate = item.optString("startDate", "");
        task.dueDate = item.optString("dueDate", "");
        task.priority = item.optString("priority", TaskEntity.PRIORITY_NORMAL);
        task.pausedUntil = item.optString("pausedUntil", "");
        task.isFavorite = item.optBoolean("isFavorite", false);
        task.isArchived = item.optBoolean("isArchived", false);
        task.createdAt = item.optString("createdAt", DateUtils.nowIsoDateTime());

        if (task.id <= 0) {
            throw new BackupException("A task has an invalid id.");
        }
        if (!categoryIds.contains(task.categoryId)) {
            throw new BackupException("A task refers to a missing category.");
        }
        if (task.groupId != null && !groupIds.contains(task.groupId)) {
            throw new BackupException("A task refers to a missing group.");
        }
        if (task.title.isEmpty()) {
            throw new BackupException("A task has no title.");
        }
        if (!readingBookIds.contains(task.readingBookId)) {
            task.readingBookId = 0;
        }
        if (!TaskEntity.TYPE_ONE_TIME.equals(task.taskType)
                && !TaskEntity.TYPE_RECURRING.equals(task.taskType)) {
            throw new BackupException("A task has an invalid type.");
        }
        if (!isKnownStatus(task.status)) {
            task.status = TaskEntity.STATUS_TODO;
        }
        if (!TaskEntity.PRIORITY_LOW.equals(task.priority)
                && !TaskEntity.PRIORITY_HIGH.equals(task.priority)) {
            task.priority = TaskEntity.PRIORITY_NORMAL;
        }
        LocalDate paused = DateUtils.parseDate(task.pausedUntil);
        task.pausedUntil = paused == null ? null : DateUtils.toIso(paused);
        LocalDate start = DateUtils.parseDate(task.startDate);
        if (start == null) {
            throw new BackupException("A task has an invalid start date.");
        }
        task.startDate = DateUtils.toIso(start);
        LocalDate due = DateUtils.parseDate(task.dueDate);
        if (due != null) {
            if (due.isBefore(start)) {
                throw new BackupException("A task is due before it starts.");
            }
            task.dueDate = DateUtils.toIso(due);
        } else {
            task.dueDate = null;
        }

        String rule = ScheduleEngine.normalizeRule(task.repeatRule);
        if (TaskEntity.TYPE_ONE_TIME.equals(task.taskType)) {
            rule = ScheduleEngine.RULE_NONE;
        } else if (ScheduleEngine.RULE_NONE.equals(rule)
                || (rule.startsWith(ScheduleEngine.RULE_DAYS_PREFIX)
                && ScheduleEngine.parseSpecificDays(rule).isEmpty())) {
            throw new BackupException("A recurring task has an invalid repeat rule.");
        }
        task.repeatRule = rule;

        if (!TaskEntity.REMINDER_NONE.equals(task.reminderType)
                && !TaskEntity.REMINDER_NOTIFICATION.equals(task.reminderType)
                && !TaskEntity.REMINDER_ALARM.equals(task.reminderType)) {
            throw new BackupException("A task has an invalid reminder type.");
        }
        if (TaskEntity.REMINDER_NONE.equals(task.reminderType)) {
            task.reminderEnabled = false;
        } else {
            task.reminderEnabled = true;
            LocalTime time = DateUtils.parseTime(task.reminderTime);
            if (time == null) {
                throw new BackupException("A task needs a reminder time for its reminder type.");
            }
            task.reminderTime = time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        }
        if (task.createdAt == null || task.createdAt.isEmpty()) {
            task.createdAt = DateUtils.nowIsoDateTime();
        }
        return task;
    }

    private static boolean isKnownStatus(String status) {
        return TaskEntity.STATUS_TODO.equals(status)
                || TaskEntity.STATUS_IN_PROGRESS.equals(status)
                || TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status);
    }

    private static boolean isReadingStatus(String status) {
        return ReadingBookEntity.STATUS_PLANNED.equals(status)
                || ReadingBookEntity.STATUS_READING.equals(status)
                || ReadingBookEntity.STATUS_COMPLETED.equals(status)
                || ReadingBookEntity.STATUS_PAUSED.equals(status);
    }

    private static boolean isGoalPeriod(String period) {
        return ReadingGoalEntity.PERIOD_DAILY.equals(period)
                || ReadingGoalEntity.PERIOD_WEEKLY.equals(period)
                || ReadingGoalEntity.PERIOD_MONTHLY.equals(period);
    }

    public static int count(List<?> list) {
        return list == null ? 0 : list.size();
    }
}

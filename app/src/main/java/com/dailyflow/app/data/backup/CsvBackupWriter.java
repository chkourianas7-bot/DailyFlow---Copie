package com.dailyflow.app.data.backup;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;

import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes one CSV per table inside a single zip. Kept separate from the JSON codec so
 * the JSON backup stays the canonical, fully validated format.
 */
public final class CsvBackupWriter {

    private CsvBackupWriter() {
    }

    public static void write(BackupData data, OutputStream output) throws Exception {
        ZipOutputStream zip = new ZipOutputStream(output);
        writeEntry(zip, "categories.csv", categoriesCsv(data));
        writeEntry(zip, "tasks.csv", tasksCsv(data));
        writeEntry(zip, "completions.csv", completionsCsv(data));
        writeEntry(zip, "notes.csv", notesCsv(data));
        writeEntry(zip, "reading_books.csv", readingBooksCsv(data));
        writeEntry(zip, "reading_sessions.csv", readingSessionsCsv(data));
        writeEntry(zip, "reading_notes.csv", readingNotesCsv(data));
        writeEntry(zip, "reading_goals.csv", readingGoalsCsv(data));
        writeEntry(zip, "settings.csv", settingsCsv(data));
        zip.finish();
        zip.flush();
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content)
            throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        OutputStreamWriter writer = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        writer.write('\ufeff');
        writer.write(content);
        writer.flush();
        zip.closeEntry();
    }

    private static String categoriesCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,name,color,icon,createdAt\r\n");
        for (CategoryEntity category : data.categories) {
            out.append(category.id).append(',')
                    .append(csv(category.name)).append(',')
                    .append(csv(category.color)).append(',')
                    .append(csv(category.icon)).append(',')
                    .append(csv(category.createdAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String tasksCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,categoryId,title,description,taskType,status,"
                + "repeatRule,reminderEnabled,reminderTime,reminderType,alarmSound,"
                + "notificationSound,startDate,dueDate,priority,readingBookId,isFavorite,"
                + "isArchived,createdAt\r\n");
        for (TaskEntity task : data.tasks) {
            out.append(task.id).append(',')
                    .append(task.categoryId).append(',')
                    .append(csv(task.title)).append(',')
                    .append(csv(task.description)).append(',')
                    .append(csv(task.taskType)).append(',')
                    .append(csv(task.status)).append(',')
                    .append(csv(task.repeatRule)).append(',')
                    .append(task.reminderEnabled ? 1 : 0).append(',')
                    .append(csv(task.reminderTime)).append(',')
                    .append(csv(task.reminderType)).append(',')
                    .append(csv(task.alarmSound)).append(',')
                    .append(csv(task.notificationSound)).append(',')
                    .append(csv(task.startDate)).append(',')
                    .append(csv(task.dueDate)).append(',')
                    .append(csv(task.priority)).append(',')
                    .append(task.readingBookId).append(',')
                    .append(task.isFavorite ? 1 : 0).append(',')
                    .append(task.isArchived ? 1 : 0).append(',')
                    .append(csv(task.createdAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String completionsCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,taskId,date,status,completedAt\r\n");
        for (TaskCompletionEntity completion : data.completions) {
            out.append(completion.id).append(',')
                    .append(completion.taskId).append(',')
                    .append(csv(completion.date)).append(',')
                    .append(csv(completion.status)).append(',')
                    .append(csv(completion.completedAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String notesCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,date,content,updatedAt\r\n");
        for (DailyNoteEntity note : data.notes) {
            out.append(note.id).append(',')
                    .append(csv(note.date)).append(',')
                    .append(csv(note.content)).append(',')
                    .append(csv(note.updatedAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String readingBooksCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,title,author,category,coverUri,totalPages,"
                + "startPage,status,createdAt,updatedAt\r\n");
        for (ReadingBookEntity book : data.readingBooks) {
            out.append(book.id).append(',')
                    .append(csv(book.title)).append(',')
                    .append(csv(book.author)).append(',')
                    .append(csv(book.category)).append(',')
                    .append(csv(book.coverUri)).append(',')
                    .append(book.totalPages).append(',')
                    .append(book.startPage).append(',')
                    .append(csv(book.status)).append(',')
                    .append(csv(book.createdAt)).append(',')
                    .append(csv(book.updatedAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String readingSessionsCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,bookId,date,startPage,endPage,pagesRead,"
                + "durationMinutes,notes,createdAt\r\n");
        for (ReadingSessionEntity session : data.readingSessions) {
            out.append(session.id).append(',')
                    .append(session.bookId).append(',')
                    .append(csv(session.date)).append(',')
                    .append(session.startPage).append(',')
                    .append(session.endPage).append(',')
                    .append(session.pagesRead).append(',')
                    .append(session.durationMinutes).append(',')
                    .append(csv(session.notes)).append(',')
                    .append(csv(session.createdAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String readingNotesCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,bookId,pageNumber,content,createdAt,"
                + "updatedAt\r\n");
        for (ReadingNoteEntity note : data.readingNotes) {
            out.append(note.id).append(',')
                    .append(note.bookId).append(',')
                    .append(note.pageNumber).append(',')
                    .append(csv(note.content)).append(',')
                    .append(csv(note.createdAt)).append(',')
                    .append(csv(note.updatedAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String readingGoalsCsv(BackupData data) {
        StringBuilder out = new StringBuilder("id,period,targetPages,targetMinutes,updatedAt\r\n");
        for (ReadingGoalEntity goal : data.readingGoals) {
            out.append(goal.id).append(',')
                    .append(csv(goal.period)).append(',')
                    .append(goal.targetPages).append(',')
                    .append(goal.targetMinutes).append(',')
                    .append(csv(goal.updatedAt)).append("\r\n");
        }
        return out.toString();
    }

    private static String settingsCsv(BackupData data) {        StringBuilder out = new StringBuilder("key,value\r\n");
        for (Map.Entry<String, String> entry : data.settings.entrySet()) {
            out.append(csv(entry.getKey())).append(',')
                    .append(csv(entry.getValue())).append("\r\n");
        }
        return out.toString();
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}

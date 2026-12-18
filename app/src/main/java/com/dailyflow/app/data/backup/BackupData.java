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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything a backup file contains, independent of the file encoding. */
public class BackupData {

    public int schemaVersion = BackupCodec.SCHEMA_VERSION;
    public String exportedAt = "";
    public final Map<String, String> settings = new LinkedHashMap<>();
    public final List<CategoryEntity> categories = new ArrayList<>();
    public final List<TaskGroupEntity> taskGroups = new ArrayList<>();
    public final List<TaskEntity> tasks = new ArrayList<>();
    public final List<TaskCompletionEntity> completions = new ArrayList<>();
    public final List<DailyNoteEntity> notes = new ArrayList<>();
    public final List<SubtaskEntity> subtasks = new ArrayList<>();
    public final List<ReadingBookEntity> readingBooks = new ArrayList<>();
    public final List<ReadingSessionEntity> readingSessions = new ArrayList<>();
    public final List<ReadingNoteEntity> readingNotes = new ArrayList<>();
    public final List<ReadingGoalEntity> readingGoals = new ArrayList<>();
}

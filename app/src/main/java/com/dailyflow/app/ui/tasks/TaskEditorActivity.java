package com.dailyflow.app.ui.tasks;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.SubtaskEntity;
import com.dailyflow.app.data.entity.TaskActivityEventEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskGroupEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.data.model.LifecycleResult;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.reminders.SoundPreview;
import com.dailyflow.app.reminders.SoundResolver;
import com.dailyflow.app.ui.common.TaskActions;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.OccurrenceDates;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.TaskLifecycleRules;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.utils.TimeTrackingEngine;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.TaskEditorViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public class TaskEditorActivity extends AppCompatActivity {

    public static final String EXTRA_TASK_ID = "extra_task_id";
    /**
     * The occurrence a caller opened the editor for (ISO yyyy-MM-dd). Occurrence-aware
     * entry points pass this so a historical day never falls back to today.
     */
    public static final String EXTRA_OCCURRENCE_DATE = "extra_occurrence_date";

    private static final DateTimeFormatter STORAGE_TIME =
            DateTimeFormatter.ofPattern("HH:mm", Locale.US);
    private static final DateTimeFormatter SESSION_DATE_TIME =
            DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault());
    private static final DateTimeFormatter SESSION_TIME =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());
    private static final int MAX_SESSION_ROWS = 20;

    private TaskEditorViewModel viewModel;
    private TaskRepository repository;

    private TextInputEditText titleInput;
    private TextInputEditText descriptionInput;
    private TextInputLayout titleLayout;
    private TextInputEditText estimatedMinutesInput;
    private TextInputEditText projectInput;
    private TextInputLayout estimatedMinutesLayout;
    private TextInputEditText nextActionInput;
    private MaterialCardView trackingCard;
    private TextView trackingStatus;
    private TextView trackingSummary;
    private TextView trackingSessionCount;
    private TextView sessionsEmpty;
    private LinearLayout sessionsContainer;
    private LinearLayout timelinePreviewContainer;
    private TextView timelineEmpty;
    private MaterialButton addNoteButton;
    private MaterialButton viewTimelineButton;
    private MaterialButton statusPrimary;
    private MaterialButton statusComplete;
    private MaterialAutoCompleteTextView categoryInput;
    private MaterialAutoCompleteTextView bookLinkInput;
    private MaterialAutoCompleteTextView repeatInput;
    private MaterialAutoCompleteTextView groupInput;
    private MaterialButtonToggleGroup typeGroup;
    private MaterialButton startDateButton;
    private MaterialButton dueDateButton;
    private MaterialButton clearDueButton;
    private MaterialButton reminderTimeButton;
    private MaterialButton reminderSoundButton;
    private MaterialButtonToggleGroup reminderTypeGroup;
    private MaterialButtonToggleGroup priorityGroup;
    private LinearLayout subtasksContainer;
    private SwitchMaterial favoriteSwitch;
    private TextInputLayout repeatLayout;
    private ChipGroup daysGroup;
    private ActivityResultLauncher<String[]> soundPickerLauncher;
    private ActivityResultLauncher<Intent> ringtoneLauncher;
    private boolean pickingAlarmRingtone;

    private final List<CategoryEntity> categories = new ArrayList<>();
    private final List<ReadingBookEntity> readingBooks = new ArrayList<>();
    private final List<TaskGroupEntity> groups = new ArrayList<>();
    private long selectedCategoryId;
    private long selectedReadingBookId;
    private Long selectedGroupId;
    private boolean readingBooksLoaded;
    private long editingTaskId;
    private TaskEntity loadedTask;
    private boolean populated;

    private LocalDate startDate = LocalDate.now();
    private LocalDate dueDate;
    private String reminderTime;
    private String reminderType = TaskEntity.REMINDER_NONE;
    private String alarmSound = "";
    private String notificationSound = "";
    private boolean pickingAlarmSound;
    private String priority = TaskEntity.PRIORITY_NORMAL;
    private boolean subtasksPopulated;
    private int repeatIndex = 1;
    private boolean bindingForm;

    private LocalDate occurrenceDate = LocalDate.now();
    private LocalDate requestedOccurrenceDate;
    private TaskCompletionEntity latestCompletion;
    private List<TaskTimeSessionEntity> latestSessions = Collections.emptyList();
    private boolean trackingStarted;
    private boolean nextActionBound;
    private String originalNextAction = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_task_editor);
        ThemeManager.applySystemBars(this);

        viewModel = new ViewModelProvider(this).get(TaskEditorViewModel.class);
        repository = TaskRepository.getInstance(this);
        editingTaskId = getIntent().getLongExtra(EXTRA_TASK_ID, 0L);
        requestedOccurrenceDate = DateUtils.parseDate(
                getIntent().getStringExtra(EXTRA_OCCURRENCE_DATE));

        MaterialToolbar toolbar = findViewById(R.id.editor_toolbar);
        toolbar.setTitle(editingTaskId > 0 ? R.string.edit_task : R.string.new_task);
        toolbar.setNavigationOnClickListener(view -> finish());
        if (editingTaskId > 0) {
            toolbar.inflateMenu(R.menu.menu_task_editor);
            toolbar.setOnMenuItemClickListener(this::onMenuItem);
        }

        bindViews();
        setupCategoryDropdown();
        setupGroupDropdown();
        setupBookDropdown();
        setupRepeatDropdown();
        setupTypeToggle();
        setupDates();
        setupReminder();
        setupSubtasks();
        setupSave();
        setupTracking();

        soundPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        applyPickedSound(uri);
                    }
                });
        ringtoneLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getParcelableExtra(
                            RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                    String key = uri == null ? SoundResolver.SILENT : uri.toString();
                    SoundPreview.play(this, key, pickingAlarmRingtone);
                    setSound(pickingAlarmRingtone, key);
                });

        viewModel.getCategories().observe(this, list -> {
            categories.clear();
            if (list != null) {
                categories.addAll(list);
            }
            bindCategories();
        });

        if (editingTaskId > 0) {
            viewModel.observeTask(editingTaskId).observe(this, task -> {
                if (task == null) {
                    return;
                }
                loadedTask = task;
                if (!populated) {
                    populated = true;
                    populate(task);
                }
                if (!trackingStarted) {
                    startTracking(task);
                }
            });
            repository.observeSubtasks(editingTaskId).observe(this, list -> {
                if (subtasksPopulated) {
                    return;
                }
                subtasksPopulated = true;
                if (list != null) {
                    for (SubtaskEntity subtask : list) {
                        addSubtaskRow(subtask.title, subtask.isDone);
                    }
                }
            });
        }
    }

    private void bindViews() {
        titleInput = findViewById(R.id.title_input);
        descriptionInput = findViewById(R.id.description_input);
        titleLayout = findViewById(R.id.title_layout);
        estimatedMinutesInput = findViewById(R.id.input_estimated_minutes);
        projectInput = findViewById(R.id.input_project);
        estimatedMinutesLayout = findViewById(R.id.estimated_minutes_layout);
        nextActionInput = findViewById(R.id.input_next_action);
        trackingCard = findViewById(R.id.card_tracking_history);
        trackingStatus = findViewById(R.id.tracking_status);
        trackingSummary = findViewById(R.id.tracking_summary);
        trackingSessionCount = findViewById(R.id.tracking_session_count);
        sessionsEmpty = findViewById(R.id.sessions_empty);
        sessionsContainer = findViewById(R.id.sessions_container);
        timelinePreviewContainer = findViewById(R.id.timeline_preview_container);
        timelineEmpty = findViewById(R.id.timeline_empty);
        addNoteButton = findViewById(R.id.btn_add_note);
        viewTimelineButton = findViewById(R.id.btn_view_timeline);
        statusPrimary = findViewById(R.id.btn_status_primary);
        statusComplete = findViewById(R.id.btn_status_complete);
        categoryInput = findViewById(R.id.category_input);
        groupInput = findViewById(R.id.group_input);
        bookLinkInput = findViewById(R.id.book_link_input);
        repeatInput = findViewById(R.id.repeat_input);
        typeGroup = findViewById(R.id.type_group);
        startDateButton = findViewById(R.id.btn_start_date);
        dueDateButton = findViewById(R.id.btn_due_date);
        clearDueButton = findViewById(R.id.btn_clear_due_date);
        reminderTimeButton = findViewById(R.id.btn_reminder_time);
        reminderSoundButton = findViewById(R.id.btn_reminder_sound);
        reminderTypeGroup = findViewById(R.id.reminder_type_group);
        priorityGroup = findViewById(R.id.priority_group);
        subtasksContainer = findViewById(R.id.subtasks_container);
        favoriteSwitch = findViewById(R.id.switch_favorite);
        repeatLayout = findViewById(R.id.repeat_layout);
        daysGroup = findViewById(R.id.days_group);
    }

    private void setupCategoryDropdown() {
        categoryInput.setOnClickListener(view -> categoryInput.showDropDown());
        categoryInput.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < categories.size()) {
                selectedCategoryId = categories.get(position).id;
            }
        });
    }

    private void setupGroupDropdown() {
        groupInput.setOnClickListener(view -> groupInput.showDropDown());
        groupInput.setOnItemClickListener((parent, view, position, id) -> {
            if (position <= 0 || position > groups.size()) {
                selectedGroupId = null;
            } else {
                selectedGroupId = groups.get(position - 1).id;
            }
        });
        bindGroups();
    }

    private void bindGroups() {
        List<TaskGroupEntity> loaded = TaskRepository.getInstance(this).getTaskGroupsSync();
        groups.clear();
        groups.add(null); // index 0 means "none"
        if (loaded != null) {
            groups.addAll(loaded);
        }
        List<String> names = new ArrayList<>();
        names.add(getString(R.string.group_none));
        for (TaskGroupEntity group : groups) {
            if (group == null) {
                continue;
            }
            names.add(group.name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, names);
        groupInput.setAdapter(adapter);

        if (selectedGroupId == null) {
            groupInput.setText(getString(R.string.group_none), false);
        } else {
            for (TaskGroupEntity group : groups) {
                if (group != null && group.id == selectedGroupId) {
                    groupInput.setText(group.name, false);
                    break;
                }
            }
        }
    }

    private void setupBookDropdown() {
        bookLinkInput.setOnClickListener(view -> bookLinkInput.showDropDown());
        bookLinkInput.setOnItemClickListener((parent, view, position, id) ->
                selectedReadingBookId = position <= 0 || position > readingBooks.size()
                        ? 0L : readingBooks.get(position - 1).id);
        ReadingRepository.getInstance(this).getBooks(new Callback<List<ReadingBookEntity>>() {
            @Override
            public void onSuccess(List<ReadingBookEntity> result) {
                readingBooks.clear();
                if (result != null) {
                    readingBooks.addAll(result);
                }
                readingBooksLoaded = true;
                bindReadingBooks();
            }

            @Override
            public void onError(String message) {
                readingBooksLoaded = true;
                bindReadingBooks();
            }
        });
    }

    private void bindReadingBooks() {
        if (!readingBooksLoaded) {
            return;
        }
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.reading_no_book_link));
        for (ReadingBookEntity book : readingBooks) {
            labels.add(book.title);
        }
        bookLinkInput.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, labels));
        int index = 0;
        for (int i = 0; i < readingBooks.size(); i++) {
            if (readingBooks.get(i).id == selectedReadingBookId) {
                index = i + 1;
                break;
            }
        }
        bookLinkInput.setText(labels.get(index), false);
    }

    private void setupRepeatDropdown() {
        String[] options = getResources().getStringArray(R.array.repeat_options);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, options);
        repeatInput.setAdapter(adapter);
        repeatInput.setText(options[repeatIndex], false);
        repeatInput.setOnClickListener(view -> repeatInput.showDropDown());
        repeatInput.setOnItemClickListener((parent, view, position, id) -> {
            repeatIndex = position;
            updateRepeatVisibility();
        });
        daysGroup.setOnCheckedStateChangeListener((group, checkedIds) ->
                updateRepeatVisibility());
    }

    private void setupTypeToggle() {
        typeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || bindingForm) {
                return;
            }
            boolean recurring = checkedId == R.id.type_recurring;
            if (recurring && repeatIndex == 0) {
                repeatIndex = 1;
                repeatInput.setText(getResources()
                        .getStringArray(R.array.repeat_options)[repeatIndex], false);
            }
            updateRepeatVisibility();
        });
    }

    private void updateRepeatVisibility() {
        boolean recurring = typeGroup.getCheckedButtonId() == R.id.type_recurring;
        repeatLayout.setVisibility(recurring ? android.view.View.VISIBLE
                : android.view.View.GONE);
        boolean specific = recurring && repeatIndex == 4;
        daysGroup.setVisibility(specific ? android.view.View.VISIBLE
                : android.view.View.GONE);
    }

    private void setupDates() {
        startDateButton.setOnClickListener(view -> pickDate(true));
        dueDateButton.setOnClickListener(view -> pickDate(false));
        clearDueButton.setOnClickListener(view -> {
            dueDate = null;
            updateDateButtons();
        });
        updateDateButtons();
    }

    private void pickDate(boolean isStart) {
        LocalDate initial = isStart ? startDate : (dueDate == null ? startDate : dueDate);
        DatePickerDialog dialog = new DatePickerDialog(this,
                (picker, year, month, day) -> {
                    LocalDate chosen = LocalDate.of(year, month + 1, day);
                    if (isStart) {
                        startDate = chosen;
                        if (dueDate != null && dueDate.isBefore(startDate)) {
                            dueDate = null;
                        }
                    } else {
                        dueDate = chosen;
                    }
                    updateDateButtons();
                },
                initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
        if (isStart) {
            dialog.getDatePicker().setMinDate(0);
        } else {
            dialog.getDatePicker().setMinDate(startDate
                    .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
        }
        dialog.show();
    }

    private void updateDateButtons() {
        startDateButton.setText(DateUtils.formatMediumDate(startDate));
        dueDateButton.setText(dueDate == null
                ? getString(R.string.optional)
                : DateUtils.formatMediumDate(dueDate));
        clearDueButton.setVisibility(dueDate == null
                ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void setupReminder() {
        reminderTime = ThemeManager.getDefaultReminderTime(this);
        reminderTypeGroup.check(R.id.reminder_type_none);
        reminderTypeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || bindingForm) {
                return;
            }
            if (checkedId == R.id.reminder_type_alarm) {
                reminderType = TaskEntity.REMINDER_ALARM;
            } else if (checkedId == R.id.reminder_type_notification) {
                reminderType = TaskEntity.REMINDER_NOTIFICATION;
            } else {
                reminderType = TaskEntity.REMINDER_NONE;
            }
            if (!TaskEntity.REMINDER_NONE.equals(reminderType)
                    && (reminderTime == null || reminderTime.isEmpty())) {
                reminderTime = ThemeManager.getDefaultReminderTime(this);
            }
            updateReminderVisibility();
            updateReminderButton();
            updateReminderSoundButton();
        });
        reminderTimeButton.setOnClickListener(view -> pickReminderTime());
        reminderSoundButton.setOnClickListener(view -> showSoundPicker(
                TaskEntity.REMINDER_ALARM.equals(reminderType)));
        updateReminderButton();
        updateReminderSoundButton();
        updateReminderVisibility();
    }

    private boolean reminderEnabled() {
        return !TaskEntity.REMINDER_NONE.equals(reminderType);
    }

    private void updateReminderVisibility() {
        int visible = reminderEnabled() ? android.view.View.VISIBLE : android.view.View.GONE;
        reminderTimeButton.setVisibility(visible);
        reminderSoundButton.setVisibility(visible);
    }

    private void updateReminderSoundButton() {
        boolean alarm = TaskEntity.REMINDER_ALARM.equals(reminderType);
        String key = alarm
                ? alarmSoundOrDefault()
                : notificationSoundOrDefault();
        reminderSoundButton.setText(getString(R.string.sound_button_format,
                getString(R.string.reminder_sound), SoundResolver.displayName(this, key)));
    }

    private String alarmSoundOrDefault() {
        return alarmSound == null || alarmSound.isEmpty()
                ? com.dailyflow.app.reminders.AlarmSettings.getDefaultAlarmSound(this)
                : alarmSound;
    }

    private String notificationSoundOrDefault() {
        return notificationSound == null || notificationSound.isEmpty()
                ? com.dailyflow.app.reminders.AlarmSettings.getDefaultNotificationSound(this)
                : notificationSound;
    }

    private void showSoundPicker(boolean alarm) {
        List<SoundResolver.Choice> choices = alarm
                ? SoundResolver.alarmChoices(this)
                : SoundResolver.notificationChoices(this);
        String current = alarm ? alarmSound : notificationSound;
        String defaultKey = alarm
                ? com.dailyflow.app.reminders.AlarmSettings.getDefaultAlarmSound(this)
                : com.dailyflow.app.reminders.AlarmSettings.getDefaultNotificationSound(this);

        List<String> labels = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        labels.add(getString(R.string.sound_use_default,
                SoundResolver.displayName(this, defaultKey)));
        keys.add("");
        for (SoundResolver.Choice choice : choices) {
            labels.add(choice.label);
            keys.add(choice.key);
        }
        boolean custom = SoundResolver.isCustom(current);
        if (custom) {
            labels.add(SoundResolver.displayName(this, current));
            keys.add(current);
        }
        int fileIndex = labels.size();
        labels.add(getString(R.string.choose_audio_file));
        int moreIndex = labels.size();
        labels.add(getString(R.string.more_system_sounds));

        int checked = 0;
        String normalizedCurrent = current == null ? "" : current;
        for (int i = 1; i < keys.size(); i++) {
            if (normalizedCurrent.equals(keys.get(i))) {
                checked = i;
                break;
            }
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(alarm ? R.string.alarm_sound : R.string.notification_sound)
                .setSingleChoiceItems(labels.toArray(new CharSequence[0]), checked,
                        (dialog, which) -> {
                            dialog.dismiss();
                            if (which >= 0 && which < keys.size()) {
                                String key = keys.get(which);
                                SoundPreview.play(this,
                                        which == 0 ? defaultKey : key, alarm);
                                setSound(alarm, key);
                            } else if (which == fileIndex) {
                                pickingAlarmSound = alarm;
                                soundPickerLauncher.launch(new String[]{"audio/*"});
                            } else if (which == moreIndex) {
                                openRingtonePicker(alarm);
                            }
                        })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openRingtonePicker(boolean alarm) {
        pickingAlarmRingtone = alarm;
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,
                alarm ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
        String current = alarm ? alarmSoundOrDefault() : notificationSoundOrDefault();
        Uri defaultUri = SoundResolver.alarmUri(this, current);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultUri);
        try {
            ringtoneLauncher.launch(intent);
        } catch (Exception exception) {
            Toast.makeText(this, R.string.sound_permission_failed, Toast.LENGTH_LONG).show();
        }
    }

    private void applyPickedSound(Uri uri) {
        boolean persisted = SoundResolver.persistReadPermission(this, uri);
        if (!persisted) {
            Toast.makeText(this, R.string.sound_permission_failed, Toast.LENGTH_LONG).show();
        }
        SoundPreview.play(this, uri.toString(), pickingAlarmSound);
        setSound(pickingAlarmSound, uri.toString());
    }

    private void setSound(boolean alarm, String key) {
        if (alarm) {
            alarmSound = key;
        } else {
            notificationSound = key;
        }
        updateReminderSoundButton();
    }

    private void pickReminderTime() {
        LocalTime current = DateUtils.parseTime(reminderTime);
        if (current == null) {
            current = LocalTime.of(9, 0);
        }
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText(R.string.reminder_time)
                .build();
        picker.addOnPositiveButtonClickListener(dialog -> {
            reminderTime = String.format(Locale.US, "%02d:%02d",
                    picker.getHour(), picker.getMinute());
            updateReminderButton();
        });
        picker.show(getSupportFragmentManager(), "reminder_time");
    }

    private void updateReminderButton() {
        reminderTimeButton.setText(reminderTime == null || reminderTime.isEmpty()
                ? getString(R.string.select_time)
                : DateUtils.formatTime(reminderTime));
    }

    private void setupSubtasks() {
        findViewById(R.id.btn_add_subtask).setOnClickListener(view ->
                addSubtaskRow("", false));
    }

    private void addSubtaskRow(String titleText, boolean done) {
        View row = getLayoutInflater().inflate(R.layout.item_subtask_edit,
                subtasksContainer, false);
        EditText title = row.findViewById(R.id.subtask_title);
        com.google.android.material.checkbox.MaterialCheckBox check =
                row.findViewById(R.id.subtask_check);
        title.setText(titleText == null ? "" : titleText);
        check.setChecked(done);
        ImageButton remove = row.findViewById(R.id.subtask_remove);
        remove.setOnClickListener(view -> subtasksContainer.removeView(row));
        subtasksContainer.addView(row);
        if (titleText == null || titleText.isEmpty()) {
            title.requestFocus();
        }
    }

    private List<SubtaskEntity> collectSubtasks() {
        List<SubtaskEntity> result = new ArrayList<>();
        for (int i = 0; i < subtasksContainer.getChildCount(); i++) {
            View row = subtasksContainer.getChildAt(i);
            EditText title = row.findViewById(R.id.subtask_title);
            com.google.android.material.checkbox.MaterialCheckBox check =
                    row.findViewById(R.id.subtask_check);
            String value = title.getText() == null ? "" : title.getText().toString().trim();
            if (value.isEmpty()) {
                continue;
            }
            SubtaskEntity subtask = new SubtaskEntity();
            subtask.title = value;
            subtask.isDone = check.isChecked();
            subtask.sortOrder = result.size();
            result.add(subtask);
        }
        return result;
    }

    private void setupSave() {        findViewById(R.id.btn_save).setOnClickListener(view -> save());
        findViewById(R.id.btn_cancel).setOnClickListener(view -> finish());
    }

    private void setupTracking() {
        trackingCard.setVisibility(editingTaskId > 0 ? View.VISIBLE : View.GONE);
        statusPrimary.setOnClickListener(view -> runPrimaryAction());
        statusComplete.setOnClickListener(view -> runLifecycle(
                TaskLifecycleRules.ACTION_COMPLETE, R.string.task_marked_done));
        addNoteButton.setOnClickListener(view -> showNoteSheet());
        viewTimelineButton.setOnClickListener(view ->
                TaskTimelineBottomSheet.newInstance(editingTaskId)
                        .show(getSupportFragmentManager(), "task_timeline"));
    }

    private void startTracking(TaskEntity task) {
        if (editingTaskId <= 0 || trackingStarted) {
            return;
        }
        trackingStarted = true;
        occurrenceDate = occurrenceDateFor(task);
        viewModel.observeCompletion(editingTaskId, occurrenceDate)
                .observe(this, this::bindCompletion);
        viewModel.observeSessions(editingTaskId, occurrenceDate).observe(this, sessions -> {
            latestSessions = sessions == null
                    ? Collections.emptyList() : sessions;
            bindSessions();
            updateTrackingSummary();
        });
        viewModel.observeEvents(editingTaskId).observe(this, this::bindTimelinePreview);
    }

    private void showNoteSheet() {
        TaskNoteBottomSheet sheet = TaskNoteBottomSheet.newInstance(
                editingTaskId, occurrenceDate.toString());
        sheet.setListener((type, content) -> viewModel.addNote(
                editingTaskId, occurrenceDate, type, content,
                new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        Toast.makeText(TaskEditorActivity.this,
                                result != null && result.isSuccess()
                                        ? R.string.note_saved : R.string.note_failed,
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String message) {
                        Toast.makeText(TaskEditorActivity.this,
                                TextUtils.isEmpty(message)
                                        ? getString(R.string.note_failed) : message,
                                Toast.LENGTH_SHORT).show();
                    }
                }));
        sheet.show(getSupportFragmentManager(), "task_note");
    }

    private void bindTimelinePreview(List<TaskActivityEventEntity> events) {
        if (timelinePreviewContainer == null) {
            return;
        }
        timelinePreviewContainer.removeAllViews();
        boolean empty = events == null || events.isEmpty();
        timelineEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            return;
        }
        int shown = 0;
        for (TaskActivityEventEntity event : events) {
            if (shown >= 5) {
                break;
            }
            TextView row = new TextView(this);
            row.setTextAppearance(R.style.TextAppearance_DailyFlow_Caption);
            row.setTextSize(12f);
            String label = TaskTimelineBottomSheet.eventLabel(this, event.type);
            String detail = TaskTimelineBottomSheet.eventDetail(event);
            row.setText(detail.isEmpty()
                    ? label
                    : getString(R.string.timeline_event_with_time, label, detail));
            row.setMaxLines(2);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setPadding(0, dpToPx(3), 0, dpToPx(3));
            timelinePreviewContainer.addView(row);
            shown++;
        }
    }

    private int dpToPx(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LocalDate occurrenceDateFor(TaskEntity task) {
        return OccurrenceDates.forEditor(requestedOccurrenceDate, task, LocalDate.now());
    }

    private void bindCompletion(TaskCompletionEntity completion) {
        latestCompletion = completion;
        String status = effectiveStatus(completion);
        trackingStatus.setText(UiUtils.statusLabel(this, status));
        trackingStatus.setTextColor(ContextCompat.getColor(this,
                UiUtils.isMutedStatus(status)
                        ? R.color.df_text_secondary : R.color.df_text_primary));
        trackingStatus.setBackgroundTintList(ColorStateList.valueOf(
                UiUtils.statusContainerColor(this, status)));

        List<String> actions = TaskLifecycleRules.actionsFor(status);
        boolean hasPrimary = actions.contains(TaskLifecycleRules.ACTION_START)
                || actions.contains(TaskLifecycleRules.ACTION_PAUSE)
                || actions.contains(TaskLifecycleRules.ACTION_RESUME)
                || actions.contains(TaskLifecycleRules.ACTION_REOPEN);
        statusPrimary.setVisibility(hasPrimary ? View.VISIBLE : View.GONE);
        statusPrimary.setText(UiUtils.primaryActionLabel(this, status));
        statusComplete.setVisibility(
                actions.contains(TaskLifecycleRules.ACTION_COMPLETE)
                        ? View.VISIBLE : View.GONE);

        if (!nextActionBound) {
            String nextAction = completion == null ? "" : completion.nextAction;
            nextActionInput.setText(nextAction);
            originalNextAction = nextAction;
            nextActionBound = true;
        }
        updateTrackingSummary();
    }

    private String effectiveStatus(TaskCompletionEntity completion) {
        if (completion != null && completion.status != null
                && !completion.status.trim().isEmpty()) {
            return completion.status;
        }
        if (loadedTask != null && !loadedTask.isRecurring()) {
            return loadedTask.status;
        }
        return TaskEntity.STATUS_TODO;
    }

    private void runPrimaryAction() {
        String status = effectiveStatus(latestCompletion);
        if (TaskEntity.STATUS_IN_PROGRESS.equals(status)) {
            runLifecycle(TaskLifecycleRules.ACTION_PAUSE, R.string.task_marked_paused);
        } else if (TaskEntity.STATUS_PAUSED.equals(status)) {
            runLifecycle(TaskLifecycleRules.ACTION_RESUME, R.string.task_marked_progress);
        } else if (TaskLifecycleRules.isTerminal(status)) {
            runLifecycle(TaskLifecycleRules.ACTION_REOPEN, R.string.task_marked_todo);
        } else {
            runLifecycle(TaskLifecycleRules.ACTION_START, R.string.task_marked_progress);
        }
    }

    private void runLifecycle(String action, int successMessage) {
        Callback<LifecycleResult> callback = new Callback<LifecycleResult>() {
            @Override
            public void onSuccess(LifecycleResult result) {
                if (result == null || !result.isSuccess()) {
                    Toast.makeText(TaskEditorActivity.this,
                            R.string.lifecycle_action_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(TaskEditorActivity.this,
                        successMessage, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(TaskEditorActivity.this,
                        TextUtils.isEmpty(message) ? getString(R.string.lifecycle_action_failed)
                                : message,
                        Toast.LENGTH_SHORT).show();
            }
        };
        switch (action) {
            case TaskLifecycleRules.ACTION_START:
                viewModel.startTask(editingTaskId, occurrenceDate, callback);
                break;
            case TaskLifecycleRules.ACTION_PAUSE:
                viewModel.pauseTask(editingTaskId, occurrenceDate, callback);
                break;
            case TaskLifecycleRules.ACTION_RESUME:
                viewModel.resumeTask(editingTaskId, occurrenceDate, callback);
                break;
            case TaskLifecycleRules.ACTION_COMPLETE:
                viewModel.completeTask(editingTaskId, occurrenceDate, callback);
                break;
            case TaskLifecycleRules.ACTION_REOPEN:
                viewModel.reopenTask(editingTaskId, occurrenceDate, callback);
                break;
            default:
                break;
        }
    }

    private void updateTrackingSummary() {
        if (trackingSummary == null) {
            return;
        }
        int estimateMinutes = latestCompletion != null
                && latestCompletion.estimatedMinutes > 0
                ? latestCompletion.estimatedMinutes
                : loadedTask == null ? 0 : loadedTask.estimatedMinutes;
        String estimateText = estimateMinutes > 0
                ? TimeTrackingEngine.formatDuration(estimateMinutes * 60L)
                : getString(R.string.estimated_not_set);
        long trackedSeconds = TimeTrackingEngine.totalSeconds(
                latestSessions, System.currentTimeMillis());
        trackingSummary.setText(getString(R.string.tracking_estimated_vs_tracked,
                estimateText, TimeTrackingEngine.formatDuration(trackedSeconds)));
        trackingSessionCount.setText(getString(
                R.string.tracking_session_count, latestSessions.size()));
    }

    private void bindSessions() {
        sessionsContainer.removeAllViews();
        sessionsEmpty.setVisibility(latestSessions.isEmpty()
                ? View.VISIBLE : View.GONE);
        long now = System.currentTimeMillis();
        int shown = 0;
        for (TaskTimeSessionEntity session : latestSessions) {
            if (shown >= MAX_SESSION_ROWS) {
                break;
            }
            View row = getLayoutInflater().inflate(
                    R.layout.item_task_session, sessionsContainer, false);
            bindSessionRow(row, session, now, () -> showCorrectSession(session));
            sessionsContainer.addView(row);
            shown++;
        }
    }

    /** Shared row binding so the session-duration and correction rules are testable. */
    static void bindSessionRow(View row, TaskTimeSessionEntity session, long nowMillis,
                               Runnable onCorrect) {
        if (row == null || session == null) {
            return;
        }
        TextView time = row.findViewById(R.id.session_time);
        TextView duration = row.findViewById(R.id.session_duration);
        TextView state = row.findViewById(R.id.session_state);
        TextView note = row.findViewById(R.id.session_note);
        MaterialButton correct = row.findViewById(R.id.btn_correct_session);

        time.setText(sessionTimeText(row.getContext(), session));
        duration.setText(TimeTrackingEngine.formatDuration(
                TimeTrackingEngine.sessionSeconds(session, nowMillis)));
        state.setText(sessionStateLabel(row.getContext(), session.state));

        String noteText = session.note == null ? "" : session.note.trim();
        note.setText(noteText);
        note.setVisibility(noteText.isEmpty() ? View.GONE : View.VISIBLE);

        boolean correctable = (TaskTimeSessionEntity.STATE_CLOSED.equals(session.state)
                || TaskTimeSessionEntity.STATE_INTERRUPTED.equals(session.state))
                && session.supersededBySessionId <= 0L;
        correct.setVisibility(correctable ? View.VISIBLE : View.GONE);
        correct.setOnClickListener(correctable
                ? view -> {
                    if (onCorrect != null) {
                        onCorrect.run();
                    }
                }
                : null);
    }

    private static String sessionTimeText(android.content.Context context,
                                          TaskTimeSessionEntity session) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime start = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(session.startedAtEpochMillis), zone);
        if (session.isRunning() || session.endedAtEpochMillis <= 0L) {
            return start.format(SESSION_DATE_TIME);
        }
        LocalDateTime end = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(session.endedAtEpochMillis), zone);
        String startText = start.format(SESSION_DATE_TIME);
        String endText = end.toLocalDate().equals(start.toLocalDate())
                ? end.format(SESSION_TIME) : end.format(SESSION_DATE_TIME);
        return context.getString(R.string.session_time_range, startText, endText);
    }

    private static String sessionStateLabel(android.content.Context context, String state) {
        if (TaskTimeSessionEntity.STATE_RUNNING.equals(state)) {
            return context.getString(R.string.session_state_running);
        }
        if (TaskTimeSessionEntity.STATE_CORRECTED.equals(state)) {
            return context.getString(R.string.session_state_corrected);
        }
        if (TaskTimeSessionEntity.STATE_INTERRUPTED.equals(state)) {
            return context.getString(R.string.session_state_interrupted);
        }
        return context.getString(R.string.session_state_closed);
    }

    private void showCorrectSession(TaskTimeSessionEntity session) {
        SessionCorrectionDialog dialog = SessionCorrectionDialog.newInstance(session);
        dialog.setListener((startMillis, endMillis, note) ->
                correctSession(session.id, startMillis, endMillis, note));
        dialog.show(getSupportFragmentManager(), "session_correction");
    }

    private void correctSession(long sessionId, long startMillis, long endMillis, String note) {
        viewModel.correctSession(sessionId, startMillis, endMillis, note,
                new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        if (result == null || !result.isSuccess()) {
                            Toast.makeText(TaskEditorActivity.this,
                                    R.string.lifecycle_action_failed,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Toast.makeText(TaskEditorActivity.this,
                                R.string.session_corrected, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String message) {
                        Toast.makeText(TaskEditorActivity.this,
                                TextUtils.isEmpty(message)
                                        ? getString(R.string.lifecycle_action_failed) : message,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void bindCategories() {
        if (categories.isEmpty()) {
            return;
        }
        List<String> names = new ArrayList<>();
        for (CategoryEntity category : categories) {
            names.add(category.name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, names);
        categoryInput.setAdapter(adapter);

        if (selectedCategoryId <= 0) {
            selectedCategoryId = categories.get(0).id;
        }
        for (CategoryEntity category : categories) {
            if (category.id == selectedCategoryId) {
                categoryInput.setText(category.name, false);
                break;
            }
        }
    }

    private void populate(TaskEntity task) {
        bindingForm = true;
        titleInput.setText(task.title);
        descriptionInput.setText(task.description);
        selectedCategoryId = task.categoryId;
        selectedReadingBookId = task.readingBookId;
        selectedGroupId = task.groupId == null ? null : task.groupId;
        favoriteSwitch.setChecked(task.isFavorite);
        startDate = DateUtils.parseDateOr(task.startDate, LocalDate.now());
        dueDate = DateUtils.parseDate(task.dueDate);
        reminderTime = task.reminderTime;
        reminderType = task.reminderType == null
                ? TaskEntity.REMINDER_NONE : task.reminderType;
        alarmSound = task.alarmSound == null ? "" : task.alarmSound;
        notificationSound = task.notificationSound == null ? "" : task.notificationSound;
        estimatedMinutesInput.setText(task.estimatedMinutes > 0
                ? String.valueOf(task.estimatedMinutes) : "");
        projectInput.setText(task.project == null ? "" : task.project);
        reminderTypeGroup.check(!task.reminderEnabled
                || TaskEntity.REMINDER_NONE.equals(reminderType)
                ? R.id.reminder_type_none
                : TaskEntity.REMINDER_ALARM.equals(reminderType)
                ? R.id.reminder_type_alarm : R.id.reminder_type_notification);
        priority = task.priority == null ? TaskEntity.PRIORITY_NORMAL : task.priority;
        priorityGroup.check(TaskEntity.PRIORITY_HIGH.equals(priority)
                ? R.id.priority_high
                : TaskEntity.PRIORITY_LOW.equals(priority)
                ? R.id.priority_low : R.id.priority_normal);
        updateReminderVisibility();
        updateReminderSoundButton();

        boolean recurring = TaskEntity.TYPE_RECURRING.equals(task.taskType);
        typeGroup.check(recurring ? R.id.type_recurring : R.id.type_one_time);
        String rule = ScheduleEngine.normalizeRule(task.repeatRule);
        repeatIndex = indexForRule(rule);
        repeatInput.setText(getResources()
                .getStringArray(R.array.repeat_options)[repeatIndex], false);
        bindSpecificDays(rule);
        bindingForm = false;

        bindCategories();
        bindReadingBooks();
        bindGroups();
        updateDateButtons();
        updateReminderButton();
        updateRepeatVisibility();
    }

    private int indexForRule(String rule) {
        switch (rule) {
            case ScheduleEngine.RULE_DAILY:
                return 1;
            case ScheduleEngine.RULE_WEEKDAYS:
                return 2;
            case ScheduleEngine.RULE_WEEKENDS:
                return 3;
            case ScheduleEngine.RULE_WEEKLY:
                return 5;
            default:
                return rule.startsWith(ScheduleEngine.RULE_DAYS_PREFIX) ? 4 : 0;
        }
    }

    private void bindSpecificDays(String rule) {
        EnumSet<DayOfWeek> days = ScheduleEngine.parseSpecificDays(rule);
        int[] chipIds = {R.id.chip_mon, R.id.chip_tue, R.id.chip_wed, R.id.chip_thu,
                R.id.chip_fri, R.id.chip_sat, R.id.chip_sun};
        DayOfWeek[] values = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY};
        for (int i = 0; i < chipIds.length; i++) {
            Chip chip = findViewById(chipIds[i]);
            chip.setChecked(days.contains(values[i]));
        }
    }

    private String selectedRule() {
        switch (repeatIndex) {
            case 1:
                return ScheduleEngine.RULE_DAILY;
            case 2:
                return ScheduleEngine.RULE_WEEKDAYS;
            case 3:
                return ScheduleEngine.RULE_WEEKENDS;
            case 4:
                return ScheduleEngine.specificDaysRule(checkedDays());
            case 5:
                return ScheduleEngine.RULE_WEEKLY;
            default:
                return ScheduleEngine.RULE_NONE;
        }
    }

    private EnumSet<DayOfWeek> checkedDays() {
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        int[] chipIds = {R.id.chip_mon, R.id.chip_tue, R.id.chip_wed, R.id.chip_thu,
                R.id.chip_fri, R.id.chip_sat, R.id.chip_sun};
        DayOfWeek[] values = {DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY};
        for (int i = 0; i < chipIds.length; i++) {
            Chip chip = findViewById(chipIds[i]);
            if (chip.isChecked()) {
                days.add(values[i]);
            }
        }
        return days;
    }

    private void save() {
        String title = titleInput.getText() == null ? "" : titleInput.getText().toString();
        if (TextUtils.isEmpty(title.trim())) {
            titleLayout.setError(getString(R.string.title_required));
            titleInput.requestFocus();
            return;
        }
        titleLayout.setError(null);

        boolean reminderOn = reminderEnabled();
        if (reminderOn && DateUtils.parseTime(reminderTime) == null) {
            Toast.makeText(this, R.string.reminder_time_required, Toast.LENGTH_LONG).show();
            return;
        }

        String estimatedText = estimatedMinutesInput.getText() == null
                ? "" : estimatedMinutesInput.getText().toString().trim();
        int estimatedMinutes = 0;
        if (!estimatedText.isEmpty()) {
            try {
                estimatedMinutes = Integer.parseInt(estimatedText);
            } catch (NumberFormatException exception) {
                estimatedMinutes = -1;
            }
            if (estimatedMinutes < 0) {
                estimatedMinutesLayout.setError(
                        getString(R.string.estimated_duration_invalid));
                estimatedMinutesInput.requestFocus();
                return;
            }
        }
        estimatedMinutesLayout.setError(null);

        TaskEntity task = loadedTask == null ? new TaskEntity() : loadedTask;
        task.id = editingTaskId;
        task.title = title.trim();
        task.description = descriptionInput.getText() == null
                ? "" : descriptionInput.getText().toString().trim();
        task.categoryId = selectedCategoryId;
        task.readingBookId = selectedReadingBookId;
        task.groupId = selectedGroupId;
        boolean recurring = typeGroup.getCheckedButtonId() == R.id.type_recurring;
        task.taskType = recurring ? TaskEntity.TYPE_RECURRING : TaskEntity.TYPE_ONE_TIME;
        task.repeatRule = recurring ? selectedRule() : ScheduleEngine.RULE_NONE;
        task.startDate = DateUtils.toIso(startDate);
        task.dueDate = dueDate == null ? null : DateUtils.toIso(dueDate);
        task.reminderEnabled = reminderOn;
        task.reminderTime = reminderOn ? reminderTime : null;
        task.reminderType = reminderOn ? reminderType : TaskEntity.REMINDER_NONE;
        task.alarmSound = alarmSound == null ? "" : alarmSound;
        task.notificationSound = notificationSound == null ? "" : notificationSound;
        task.estimatedMinutes = estimatedMinutes;
        task.project = projectInput.getText() == null
                ? "" : projectInput.getText().toString().trim();
        int priorityId = priorityGroup.getCheckedButtonId();
        task.priority = priorityId == R.id.priority_high
                ? TaskEntity.PRIORITY_HIGH
                : priorityId == R.id.priority_low
                ? TaskEntity.PRIORITY_LOW : TaskEntity.PRIORITY_NORMAL;
        task.subtasks = collectSubtasks();
        task.isFavorite = favoriteSwitch.isChecked();
        if (task.status == null || task.status.isEmpty()) {
            task.status = TaskEntity.STATUS_TODO;
        }

        setSaving(true);
        viewModel.saveTask(task, new Callback<Long>() {
            @Override
            public void onSuccess(Long result) {
                persistNextActionIfChanged(() -> {
                    Toast.makeText(TaskEditorActivity.this,
                            editingTaskId > 0 ? R.string.task_updated : R.string.task_saved,
                            Toast.LENGTH_SHORT).show();
                    finish();
                });
            }

            @Override
            public void onError(String message) {
                setSaving(false);
                Toast.makeText(TaskEditorActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    /**
     * The next action belongs to the occurrence, not the task definition, so it is saved
     * through the lifecycle repository only when the user actually changed it.
     */
    private void persistNextActionIfChanged(Runnable onDone) {
        String nextAction = nextActionInput.getText() == null
                ? "" : nextActionInput.getText().toString().trim();
        if (editingTaskId <= 0 || nextAction.equals(originalNextAction)) {
            onDone.run();
            return;
        }
        viewModel.setNextAction(editingTaskId, occurrenceDate, nextAction,
                new Callback<LifecycleResult>() {
                    @Override
                    public void onSuccess(LifecycleResult result) {
                        onDone.run();
                    }

                    @Override
                    public void onError(String message) {
                        onDone.run();
                    }
                });
    }

    private void setSaving(boolean saving) {
        findViewById(R.id.btn_save).setEnabled(!saving);
        findViewById(R.id.btn_cancel).setEnabled(!saving);
    }

    private boolean onMenuItem(MenuItem item) {
        if (item.getItemId() == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return false;
    }

    private void confirmDelete() {
        String title = loadedTask == null ? "" : loadedTask.title;
        TaskActions.confirmDelete(this, title, () -> {
            ReminderScheduler.cancel(this, editingTaskId);
            repository.deleteTask(editingTaskId, new Callback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    Toast.makeText(TaskEditorActivity.this, R.string.task_deleted,
                            Toast.LENGTH_SHORT).show();
                    finish();
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(TaskEditorActivity.this, message,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}

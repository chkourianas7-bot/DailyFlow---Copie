package com.dailyflow.app.ui.profile;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.TimePicker;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.dailyflow.app.BuildConfig;
import com.dailyflow.app.R;
import com.dailyflow.app.data.backup.BackupData;
import com.dailyflow.app.data.backup.BackupRepository;
import com.dailyflow.app.data.model.DataOverview;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.reminders.AlarmScheduler;
import com.dailyflow.app.reminders.AlarmSettings;
import com.dailyflow.app.reminders.DailySummaryScheduler;
import com.dailyflow.app.reminders.NotificationHelper;
import com.dailyflow.app.reminders.ReminderScheduler;
import com.dailyflow.app.reminders.SoundPreview;
import com.dailyflow.app.reminders.SoundResolver;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.utils.UiUtils;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalTime;

public class ProfileFragment extends Fragment {

    private TextView nameView;
    private TextView initialsView;
    private TextView nameValue;
    private TextView defaultReminderValue;
    private TextView alarmSoundValue;
    private TextView notificationSoundValue;
    private TextView alarmVolumeValue;
    private TextView autoStopValue;
    private TextView snoozeValue;
    private TextView exactAlarmValue;
    private SwitchMaterial fullScreenSwitch;
    private SwitchMaterial vibrateSwitch;
    private SwitchMaterial dailySummarySwitch;
    private boolean bindingAlarm;
    private TextView dataOverviewValue;
    private TextView versionValue;
    private SwitchMaterial notificationsSwitch;
    private MaterialButtonToggleGroup themeGroup;
    private boolean bindingSwitch;
    private boolean bindingTheme;

    private TaskRepository repository;
    private BackupRepository backupRepository;
    private ActivityResultLauncher<String> exportJsonLauncher;
    private ActivityResultLauncher<String> exportCsvLauncher;
    private ActivityResultLauncher<String[]> importLauncher;
    private ActivityResultLauncher<String[]> alarmSoundLauncher;
    private ActivityResultLauncher<String[]> notificationSoundLauncher;
    private ActivityResultLauncher<Intent> ringtoneLauncher;
    private boolean pickingAlarmRingtone;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exportJsonLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/json"),
                uri -> {
                    if (uri != null) {
                        exportJson(uri);
                    }
                });
        exportCsvLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/zip"),
                uri -> {
                    if (uri != null) {
                        exportCsv(uri);
                    }
                });
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        readBackup(uri);
                    }
                });
        alarmSoundLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        SoundResolver.persistReadPermission(requireContext(), uri);
                        AlarmSettings.setDefaultAlarmSound(requireContext(), uri.toString());
                        bindProfile();
                        ReminderScheduler.rescheduleAll(requireContext());
                    }
                });
        notificationSoundLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        SoundResolver.persistReadPermission(requireContext(), uri);
                        AlarmSettings.setDefaultNotificationSound(requireContext(), uri.toString());
                        bindProfile();
                        SoundPreview.play(requireContext(), uri.toString(), false);
                        ReminderScheduler.rescheduleAll(requireContext());
                    }
                });
        ringtoneLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != android.app.Activity.RESULT_OK
                            || result.getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getParcelableExtra(
                            RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                    String key = uri == null ? SoundResolver.SILENT : uri.toString();
                    if (pickingAlarmRingtone) {
                        AlarmSettings.setDefaultAlarmSound(requireContext(), key);
                    } else {
                        AlarmSettings.setDefaultNotificationSound(requireContext(), key);
                    }
                    SoundPreview.play(requireContext(), key, pickingAlarmRingtone);
                    bindProfile();
                    ReminderScheduler.rescheduleAll(requireContext());
                });
    }
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = TaskRepository.getInstance(requireContext());
        backupRepository = BackupRepository.getInstance(requireContext());

        nameView = view.findViewById(R.id.profile_name);
        initialsView = view.findViewById(R.id.profile_initials);
        nameValue = view.findViewById(R.id.profile_name_value);
        themeGroup = view.findViewById(R.id.theme_group);
        defaultReminderValue = view.findViewById(R.id.default_reminder_value);
        alarmSoundValue = view.findViewById(R.id.default_alarm_sound_value);
        notificationSoundValue = view.findViewById(R.id.default_notification_sound_value);
        alarmVolumeValue = view.findViewById(R.id.alarm_volume_value);
        autoStopValue = view.findViewById(R.id.auto_stop_value);
        snoozeValue = view.findViewById(R.id.snooze_duration_value);
        exactAlarmValue = view.findViewById(R.id.exact_alarm_value);
        fullScreenSwitch = view.findViewById(R.id.switch_full_screen);
        vibrateSwitch = view.findViewById(R.id.switch_vibrate);
        dailySummarySwitch = view.findViewById(R.id.switch_daily_summary);
        dataOverviewValue = view.findViewById(R.id.data_overview_value);
        versionValue = view.findViewById(R.id.version_value);
        notificationsSwitch = view.findViewById(R.id.switch_notifications);

        versionValue.setText(getString(R.string.app_version, BuildConfig.VERSION_NAME));

        view.findViewById(R.id.row_display_name).setOnClickListener(view1 ->
                editName());
        view.findViewById(R.id.btn_edit_profile).setOnClickListener(view1 ->
                editName());
        view.findViewById(R.id.row_notes).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openNotes());
        view.findViewById(R.id.row_categories).setOnClickListener(view1 ->
                ((MainActivity) requireActivity()).openCategories());
        themeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || bindingTheme) {
                return;
            }
            String mode = checkedId == R.id.theme_light
                    ? ThemeManager.MODE_LIGHT
                    : checkedId == R.id.theme_dark
                    ? ThemeManager.MODE_DARK
                    : ThemeManager.MODE_SYSTEM;
            ThemeManager.setThemeMode(requireContext(), mode);
        });
        view.findViewById(R.id.row_notifications).setOnClickListener(view1 ->
                notificationsSwitch.toggle());
        view.findViewById(R.id.row_default_reminder).setOnClickListener(view1 ->
                chooseDefaultReminder());
        view.findViewById(R.id.row_default_alarm_sound).setOnClickListener(view1 ->
                chooseDefaultAlarmSound());
        view.findViewById(R.id.row_default_notification_sound).setOnClickListener(view1 ->
                chooseDefaultNotificationSound());
        view.findViewById(R.id.row_alarm_volume).setOnClickListener(view1 ->
                chooseAlarmVolume());
        view.findViewById(R.id.row_auto_stop).setOnClickListener(view1 ->
                chooseAutoStop());
        view.findViewById(R.id.row_test_alarm).setOnClickListener(view1 ->
                testAlarm());
        view.findViewById(R.id.row_snooze_duration).setOnClickListener(view1 ->
                chooseSnoozeDuration());
        view.findViewById(R.id.row_exact_alarm).setOnClickListener(view1 ->
                openExactAlarmSettings());
        fullScreenSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!bindingAlarm) {
                AlarmSettings.setFullScreenEnabled(requireContext(), checked);
            }
        });
        vibrateSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!bindingAlarm) {
                AlarmSettings.setVibrateEnabled(requireContext(), checked);
            }
        });
        dailySummarySwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!bindingAlarm) {
                AlarmSettings.setDailySummaryEnabled(requireContext(), checked);
                DailySummaryScheduler.schedule(requireContext());
            }
        });
        view.findViewById(R.id.row_export).setOnClickListener(view1 ->
                exportJsonLauncher.launch(backupFileName("dailyflow-backup-", "json")));
        view.findViewById(R.id.row_export_csv).setOnClickListener(view1 ->
                exportCsvLauncher.launch(backupFileName("dailyflow-csv-", "zip")));
        view.findViewById(R.id.row_import).setOnClickListener(view1 ->
                importLauncher.launch(new String[]{"application/json", "text/plain",
                        "application/octet-stream"}));
        view.findViewById(R.id.row_clear).setOnClickListener(view1 ->
                confirmClearData());
        view.findViewById(R.id.row_about).setOnClickListener(view1 ->
                showAbout());

        notificationsSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingSwitch) {
                return;
            }
            ThemeManager.setNotificationsEnabled(requireContext(), checked);
            if (checked) {
                ReminderScheduler.setEnabled(requireContext(), true);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && ContextCompat.checkSelfPermission(requireContext(),
                        Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    ((MainActivity) requireActivity()).requestNotificationPermission();
                }
            } else {
                ReminderScheduler.setEnabled(requireContext(), false);
            }
            UiUtils.showMessage(requireView(), getString(checked
                    ? R.string.notifications_enabled : R.string.notifications_disabled));
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() == null) {
            return;
        }
        bindProfile();
        loadOverview();
    }

    private void bindProfile() {
        String name = ThemeManager.getDisplayName(requireContext());
        String visibleName = name.isEmpty() ? getString(R.string.add_your_name) : name;
        nameView.setText(visibleName);
        initialsView.setText(UiUtils.initials(name));
        nameValue.setText(visibleName);

        bindingTheme = true;
        String mode = ThemeManager.getThemeMode(requireContext());
        if (ThemeManager.MODE_LIGHT.equals(mode)) {
            themeGroup.check(R.id.theme_light);
        } else if (ThemeManager.MODE_DARK.equals(mode)) {
            themeGroup.check(R.id.theme_dark);
        } else {
            themeGroup.check(R.id.theme_system);
        }
        bindingTheme = false;

        defaultReminderValue.setText(DateUtils.formatTime(
                ThemeManager.getDefaultReminderTime(requireContext())));

        alarmSoundValue.setText(SoundResolver.displayName(requireContext(),
                AlarmSettings.getDefaultAlarmSound(requireContext())));
        notificationSoundValue.setText(SoundResolver.displayName(requireContext(),
                AlarmSettings.getDefaultNotificationSound(requireContext())));
        alarmVolumeValue.setText(getString(R.string.alarm_volume_value,
                AlarmSettings.getAlarmVolumePercent(requireContext())));
        int autoStop = AlarmSettings.getAutoStopMinutes(requireContext());
        autoStopValue.setText(autoStop == 0
                ? getString(R.string.auto_stop_off)
                : autoStop == 1
                ? getString(R.string.auto_stop_minute)
                : getString(R.string.auto_stop_minutes, autoStop));
        snoozeValue.setText(getString(R.string.snooze_minutes,
                AlarmSettings.getSnoozeMinutes(requireContext())));
        bindingAlarm = true;
        fullScreenSwitch.setChecked(AlarmSettings.isFullScreenEnabled(requireContext()));
        vibrateSwitch.setChecked(AlarmSettings.isVibrateEnabled(requireContext()));
        dailySummarySwitch.setChecked(AlarmSettings.isDailySummaryEnabled(requireContext()));
        bindingAlarm = false;

        boolean exactAllowed = AlarmScheduler.canScheduleExact(requireContext());
        requireView().findViewById(R.id.row_exact_alarm).setVisibility(View.VISIBLE);
        requireView().findViewById(R.id.exact_alarm_divider).setVisibility(View.VISIBLE);
        exactAlarmValue.setText(exactAllowed
                ? R.string.exact_alarm_granted : R.string.exact_alarm_required);

        bindingSwitch = true;
        notificationsSwitch.setChecked(ThemeManager.notificationsEnabled(requireContext()));
        bindingSwitch = false;
    }

    private void loadOverview() {
        repository.getDataOverview(new Callback<DataOverview>() {
            @Override
            public void onSuccess(DataOverview result) {
                if (getView() == null) {
                    return;
                }
                dataOverviewValue.setText(getString(R.string.data_overview,
                        result.tasks, result.categories, result.notes));
            }
        });
    }

    private void editName() {
        View content = getLayoutInflater().inflate(R.layout.dialog_text_input, null, false);
        EditText input = content.findViewById(R.id.dialog_text_input);
        input.setText(ThemeManager.getDisplayName(requireContext()));
        input.setSelection(input.getText().length());

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.edit_profile)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    ThemeManager.setDisplayName(requireContext(),
                            input.getText().toString());
                    bindProfile();
                })
                .show();
    }

    private void chooseDefaultReminder() {
        LocalTime current = DateUtils.parseTime(
                ThemeManager.getDefaultReminderTime(requireContext()));
        if (current == null) {
            current = LocalTime.of(9, 0);
        }
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText(R.string.default_reminder)
                .build();
        picker.addOnPositiveButtonClickListener(dialog -> {
            String value = String.format(java.util.Locale.US, "%02d:%02d",
                    picker.getHour(), picker.getMinute());
            ThemeManager.setDefaultReminderTime(requireContext(), value);
            defaultReminderValue.setText(DateUtils.formatTime(value));
        });
        picker.show(getParentFragmentManager(), "default_reminder_time");
    }

    private void chooseDefaultAlarmSound() {
        java.util.List<SoundResolver.Choice> choices =
                SoundResolver.alarmChoices(requireContext());
        CharSequence[] labels = new CharSequence[choices.size() + 2];
        String current = AlarmSettings.getDefaultAlarmSound(requireContext());
        int checked = 0;
        for (int i = 0; i < choices.size(); i++) {
            labels[i] = choices.get(i).label;
            if (choices.get(i).key.equals(current)) {
                checked = i;
            }
        }
        labels[choices.size()] = getString(R.string.choose_audio_file);
        labels[choices.size() + 1] = getString(R.string.more_system_sounds);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.default_alarm_sound)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which >= 0 && which < choices.size()) {
                        String key = choices.get(which).key;
                        AlarmSettings.setDefaultAlarmSound(requireContext(), key);
                        SoundPreview.play(requireContext(), key, true);
                        bindProfile();
                        ReminderScheduler.rescheduleAll(requireContext());
                    } else if (which == choices.size()) {
                        alarmSoundLauncher.launch(new String[]{"audio/*"});
                    } else if (which == choices.size() + 1) {
                        openRingtonePicker(true);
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
        String current = alarm
                ? AlarmSettings.getDefaultAlarmSound(requireContext())
                : AlarmSettings.getDefaultNotificationSound(requireContext());
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                SoundResolver.alarmUri(requireContext(), current));
        try {
            ringtoneLauncher.launch(intent);
        } catch (Exception exception) {
            showMessage(R.string.sound_permission_failed);
        }
    }

    private void chooseDefaultNotificationSound() {
        java.util.List<SoundResolver.Choice> choices =
                SoundResolver.notificationChoices(requireContext());
        CharSequence[] labels = new CharSequence[choices.size() + 2];
        String current = AlarmSettings.getDefaultNotificationSound(requireContext());
        int checked = 0;
        for (int i = 0; i < choices.size(); i++) {
            labels[i] = choices.get(i).label;
            if (choices.get(i).key.equals(current)) {
                checked = i;
            }
        }
        labels[choices.size()] = getString(R.string.choose_audio_file);
        labels[choices.size() + 1] = getString(R.string.more_system_sounds);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.default_notification_sound)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which >= 0 && which < choices.size()) {
                        String key = choices.get(which).key;
                        AlarmSettings.setDefaultNotificationSound(requireContext(), key);
                        SoundPreview.play(requireContext(), key, false);
                        bindProfile();
                        ReminderScheduler.rescheduleAll(requireContext());
                    } else if (which == choices.size()) {
                        notificationSoundLauncher.launch(new String[]{"audio/*"});
                    } else if (which == choices.size() + 1) {
                        openRingtonePicker(false);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseAlarmVolume() {
        final int[] options = {25, 50, 75, 100};
        CharSequence[] labels = new CharSequence[options.length];
        int current = AlarmSettings.getAlarmVolumePercent(requireContext());
        int checked = options.length - 1;
        for (int i = 0; i < options.length; i++) {
            labels[i] = getString(R.string.alarm_volume_value, options[i]);
            if (options[i] == current) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.alarm_volume)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    AlarmSettings.setAlarmVolumePercent(requireContext(), options[which]);
                    dialog.dismiss();
                    bindProfile();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseAutoStop() {
        final int[] options = {0, 1, 5, 10, 15};
        CharSequence[] labels = new CharSequence[options.length];
        int current = AlarmSettings.getAutoStopMinutes(requireContext());
        int checked = 0;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i] == 0
                    ? getString(R.string.auto_stop_off)
                    : options[i] == 1
                    ? getString(R.string.auto_stop_minute)
                    : getString(R.string.auto_stop_minutes, options[i]);
            if (options[i] == current) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.auto_stop_alarm)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    AlarmSettings.setAutoStopMinutes(requireContext(), options[which]);
                    dialog.dismiss();
                    bindProfile();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void testAlarm() {
        SoundPreview.play(requireContext(),
                AlarmSettings.getDefaultAlarmSound(requireContext()), true);
        if (AlarmSettings.isVibrateEnabled(requireContext())) {
            android.os.Vibrator vibrator = (android.os.Vibrator)
                    requireContext().getSystemService(android.content.Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(
                            600, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(600);
                }
            }
        }
        showMessage(R.string.test_alarm_desc);
    }

    private void chooseSnoozeDuration() {        final int[] options = {1, 3, 5, 10, 15, 30};
        CharSequence[] labels = new CharSequence[options.length];
        int current = AlarmSettings.getSnoozeMinutes(requireContext());
        int checked = 0;
        for (int i = 0; i < options.length; i++) {
            labels[i] = getString(R.string.snooze_minutes, options[i]);
            if (options[i] == current) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.snooze_duration)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    AlarmSettings.setSnoozeMinutes(requireContext(), options[which]);
                    dialog.dismiss();
                    bindProfile();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + requireContext().getPackageName()));
                startActivity(intent);
            } catch (Exception exception) {
                showMessage(R.string.exact_alarm_required);
            }
        }
    }

    private String backupFileName(String prefix, String extension) {
        return prefix + LocalDate.now() + "." + extension;
    }

    private void exportJson(Uri uri) {
        try {
            OutputStream output = requireContext().getContentResolver().openOutputStream(uri);
            if (output == null) {
                throw new IllegalStateException("The file could not be opened.");
            }
            backupRepository.exportJson(output, new Callback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    showMessage(R.string.backup_exported);
                }

                @Override
                public void onError(String message) {
                    showMessage(message);
                }
            });
        } catch (Exception exception) {
            showMessage(getString(R.string.backup_failed, exception.getMessage()));
        }
    }

    private void exportCsv(Uri uri) {
        try {
            OutputStream output = requireContext().getContentResolver().openOutputStream(uri);
            if (output == null) {
                throw new IllegalStateException("The file could not be opened.");
            }
            backupRepository.exportCsvZip(output, new Callback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    showMessage(R.string.csv_exported);
                }

                @Override
                public void onError(String message) {
                    showMessage(message);
                }
            });
        } catch (Exception exception) {
            showMessage(getString(R.string.backup_failed, exception.getMessage()));
        }
    }

    private void readBackup(Uri uri) {
        try {
            InputStream input = requireContext().getContentResolver().openInputStream(uri);
            if (input == null) {
                throw new IllegalStateException("The file could not be opened.");
            }
            backupRepository.readJson(input, new Callback<BackupData>() {
                @Override
                public void onSuccess(BackupData result) {
                    confirmRestore(result);
                }

                @Override
                public void onError(String message) {
                    showMessage(message);
                }
            });
        } catch (Exception exception) {
            showMessage(getString(R.string.backup_failed, exception.getMessage()));
        }
    }

    private void confirmRestore(BackupData data) {
        String summary = getString(R.string.backup_summary,
                data.categories.size(), data.tasks.size(),
                data.completions.size(), data.notes.size());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.restore_backup_title)
                .setMessage(getString(R.string.restore_backup_message, summary))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.restore, (dialog, which) -> restore(data))
                .show();
    }

    private void restore(BackupData data) {
        backupRepository.replaceAll(data, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                BackupRepository.applySettings(requireContext(), data);
                ReminderScheduler.rescheduleAll(requireContext());
                com.dailyflow.app.widget.TodayWidgetProvider.refresh(requireContext());
                showMessage(R.string.backup_restored);
                bindProfile();
                loadOverview();
            }

            @Override
            public void onError(String message) {
                showMessage(message);
            }
        });
    }

    private void showMessage(int stringRes) {
        if (getView() != null) {
            UiUtils.showMessage(requireView(), getString(stringRes));
        }
    }

    private void showMessage(String message) {
        if (getView() != null && message != null && !message.isEmpty()) {
            UiUtils.showMessage(requireView(), message);
        }
    }

    private void confirmClearData() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.clear_data_title)
                .setMessage(R.string.clear_data_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.clear, (dialog, which) ->
                        repository.clearAllData(new Callback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                ReminderScheduler.cancelAll(requireContext());
                                NotificationHelper.cancelAll(requireContext());
                                UiUtils.showMessage(requireView(),
                                        getString(R.string.data_cleared));
                                loadOverview();
                            }

                            @Override
                            public void onError(String message) {
                                UiUtils.showMessage(requireView(), message);
                            }
                        }))
                .show();
    }

    private void showAbout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.about_dailyflow)
                .setMessage(R.string.about_message)
                .setPositiveButton(R.string.close, null)
                .show();
    }
}

package com.dailyflow.app.ui.tasks;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.utils.DateUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Append-only session correction. The original row is never rewritten by the UI; the
 * repository marks it CORRECTED and stores a replacement. Interrupted sessions are shown
 * with a neutral warning because their uncertain time is excluded until corrected.
 */
public class SessionCorrectionDialog extends DialogFragment {

    public interface Listener {
        void onSaveCorrection(long startMillis, long endMillis, String note);
    }

    private static final String ARG_START = "arg_start";
    private static final String ARG_END = "arg_end";
    private static final String ARG_STATE = "arg_state";
    private static final String ARG_NOTE = "arg_note";
    private static final String STATE_START = "state_start";
    private static final String STATE_END = "state_end";
    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());

    private Listener listener;
    private LocalDateTime start;
    private LocalDateTime end;
    private TextView warning;
    private MaterialButton startDateButton;
    private MaterialButton startTimeButton;
    private MaterialButton endDateButton;
    private MaterialButton endTimeButton;
    private TextInputEditText noteInput;

    public static SessionCorrectionDialog newInstance(TaskTimeSessionEntity session) {
        SessionCorrectionDialog dialog = new SessionCorrectionDialog();
        long startMillis = session == null ? System.currentTimeMillis()
                : session.startedAtEpochMillis;
        long endMillis = session == null ? startMillis + 25L * 60L * 1000L
                : session.endedAtEpochMillis;
        if (endMillis <= startMillis) {
            endMillis = startMillis + 25L * 60L * 1000L;
        }
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_START, startMillis);
        arguments.putLong(ARG_END, endMillis);
        arguments.putString(ARG_STATE, session == null ? "" : session.state);
        arguments.putString(ARG_NOTE, session == null ? "" : session.note);
        dialog.setArguments(arguments);
        return dialog;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_session_correction, null);
        warning = view.findViewById(R.id.correction_warning);
        startDateButton = view.findViewById(R.id.correction_start_date);
        startTimeButton = view.findViewById(R.id.correction_start_time);
        endDateButton = view.findViewById(R.id.correction_end_date);
        endTimeButton = view.findViewById(R.id.correction_end_time);
        noteInput = view.findViewById(R.id.correction_note_input);

        Bundle arguments = getArguments();
        long startMillis = arguments == null ? System.currentTimeMillis()
                : arguments.getLong(ARG_START, System.currentTimeMillis());
        long endMillis = arguments == null ? startMillis + 25L * 60L * 1000L
                : arguments.getLong(ARG_END, startMillis + 25L * 60L * 1000L);
        String state = arguments == null ? "" : arguments.getString(ARG_STATE, "");
        String note = arguments == null ? "" : arguments.getString(ARG_NOTE, "");

        if (savedInstanceState != null) {
            LocalDateTime restoredStart = TaskTimelineBottomSheet.parseCreatedAt(
                    savedInstanceState.getString(STATE_START));
            LocalDateTime restoredEnd = TaskTimelineBottomSheet.parseCreatedAt(
                    savedInstanceState.getString(STATE_END));
            start = restoredStart == null
                    ? toLocal(startMillis) : restoredStart;
            end = restoredEnd == null ? toLocal(endMillis) : restoredEnd;
        } else {
            start = toLocal(startMillis);
            end = toLocal(endMillis);
        }
        warning.setVisibility(TaskTimeSessionEntity.STATE_INTERRUPTED.equals(state)
                ? View.VISIBLE : View.GONE);
        if (noteInput != null) {
            noteInput.setText(note);
        }

        startDateButton.setOnClickListener(button -> pickDate(true));
        startTimeButton.setOnClickListener(button -> pickTime(true));
        endDateButton.setOnClickListener(button -> pickDate(false));
        endTimeButton.setOnClickListener(button -> pickTime(false));
        updateLabels();

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.correction_title)
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.correction_save, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(shown -> dialog
                .getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(button -> save()));
        return dialog;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (start != null) {
            outState.putString(STATE_START, DateUtils.toIsoDateTime(start));
        }
        if (end != null) {
            outState.putString(STATE_END, DateUtils.toIsoDateTime(end));
        }
    }

    private void pickDate(boolean isStart) {
        LocalDateTime current = isStart ? start : end;
        LocalDate date = current.toLocalDate();
        new DatePickerDialog(requireContext(), (picker, year, month, day) -> {
            LocalDate chosen = LocalDate.of(year, month + 1, day);
            if (isStart) {
                start = chosen.atTime(start.toLocalTime());
            } else {
                end = chosen.atTime(end.toLocalTime());
            }
            updateLabels();
        }, date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth()).show();
    }

    private void pickTime(boolean isStart) {
        LocalDateTime current = isStart ? start : end;
        LocalTime time = current.toLocalTime();
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(time.getHour())
                .setMinute(time.getMinute())
                .setTitleText(isStart ? R.string.session_start_time : R.string.session_end_time)
                .build();
        picker.addOnPositiveButtonClickListener(dialog -> {
            LocalTime chosen = LocalTime.of(picker.getHour(), picker.getMinute());
            if (isStart) {
                start = start.toLocalDate().atTime(chosen);
            } else {
                end = end.toLocalDate().atTime(chosen);
            }
            updateLabels();
        });
        picker.show(getParentFragmentManager(), "correction_time_" + isStart);
    }

    private void updateLabels() {
        startDateButton.setText(DateUtils.formatFullDate(start.toLocalDate()));
        startTimeButton.setText(start.toLocalTime().format(CLOCK));
        endDateButton.setText(DateUtils.formatFullDate(end.toLocalDate()));
        endTimeButton.setText(end.toLocalTime().format(CLOCK));
    }

    private void save() {
        long startMillis = start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endMillis = end.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (endMillis <= startMillis) {
            Toast.makeText(requireContext(), R.string.correction_invalid_range,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String note = noteInput == null || noteInput.getText() == null
                ? "" : noteInput.getText().toString().trim();
        if (listener != null) {
            listener.onSaveCorrection(startMillis, endMillis, note);
        }
        dismiss();
    }

    private static LocalDateTime toLocal(long epochMillis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis),
                ZoneId.systemDefault());
    }
}

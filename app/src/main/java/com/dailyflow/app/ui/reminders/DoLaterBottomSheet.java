package com.dailyflow.app.ui.reminders;

import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.utils.DateUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Compact Do Later chooser. Every option schedules a one-off reminder and leaves the
 * task's deadline and original deadline untouched.
 */
public class DoLaterBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onDoLater(LocalDateTime triggerAt, String reasonCode, String reasonText);

        void onDismissed();
    }

    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_REMINDER_TIME = "arg_reminder_time";

    private Listener listener;
    private ChipGroup reasonChips;
    private TextInputEditText reasonText;
    private String reminderTime;
    private boolean actionChosen;

    public static DoLaterBottomSheet newInstance(String taskTitle, String reminderTime) {
        DoLaterBottomSheet sheet = new DoLaterBottomSheet();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_TITLE, taskTitle == null ? "" : taskTitle);
        arguments.putString(ARG_REMINDER_TIME, reminderTime == null ? "" : reminderTime);
        sheet.setArguments(arguments);
        return sheet;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_do_later, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        reasonChips = view.findViewById(R.id.do_later_reason_chips);
        reasonText = view.findViewById(R.id.do_later_reason_text);
        Bundle arguments = getArguments();
        String title = arguments == null ? "" : arguments.getString(ARG_TITLE, "");
        reminderTime = arguments == null
                ? "" : arguments.getString(ARG_REMINDER_TIME, "");
        ((android.widget.TextView) view.findViewById(R.id.do_later_subtitle))
                .setText(getString(R.string.do_later_subtitle, title));

        option(view, R.id.do_later_10_minutes, 10);
        option(view, R.id.do_later_30_minutes, 30);
        option(view, R.id.do_later_1_hour, 60);
        view.findViewById(R.id.do_later_tonight)
                .setOnClickListener(button -> submit(tonight()));
        view.findViewById(R.id.do_later_tomorrow)
                .setOnClickListener(button -> submit(tomorrow()));
        view.findViewById(R.id.do_later_custom)
                .setOnClickListener(button -> pickCustomDateTime());
    }

    private void option(View root, int id, int minutes) {
        MaterialButton button = root.findViewById(id);
        button.setOnClickListener(view -> submit(LocalDateTime.now().plusMinutes(minutes)));
    }

    private LocalDateTime tonight() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime eight = now.toLocalDate().atTime(20, 0);
        return eight.isAfter(now) ? eight : now.plusHours(1);
    }

    private LocalDateTime tomorrow() {
        LocalTime time = DateUtils.parseTime(reminderTime);
        if (time == null) {
            time = LocalTime.of(9, 0);
        }
        return LocalDate.now().plusDays(1).atTime(time);
    }

    private void pickCustomDateTime() {
        LocalDate today = LocalDate.now();
        DatePickerDialog datePicker = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) ->
                        pickCustomTime(LocalDate.of(year, month + 1, dayOfMonth)),
                today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth());
        datePicker.show();
    }

    private void pickCustomTime(LocalDate selectedDate) {
        LocalTime now = LocalTime.now();
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(now.getHour())
                .setMinute(now.getMinute())
                .setTitleText(R.string.select_time)
                .build();
        picker.addOnPositiveButtonClickListener(dialog ->
                submit(selectedDate.atTime(picker.getHour(), picker.getMinute())));
        picker.show(getParentFragmentManager(), "do_later_time");
    }

    private void submit(LocalDateTime triggerAt) {
        if (triggerAt == null || !triggerAt.isAfter(LocalDateTime.now())) {
            Toast.makeText(requireContext(), R.string.do_later_future_time,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        actionChosen = true;
        if (listener != null) {
            listener.onDoLater(triggerAt, reasonCode(), reasonText());
        }
        dismiss();
    }

    private String reasonCode() {
        int checked = reasonChips == null ? View.NO_ID : reasonChips.getCheckedChipId();
        if (checked == R.id.do_later_reason_busy) {
            return "BUSY";
        }
        if (checked == R.id.do_later_reason_not_now) {
            return "NOT_NOW";
        }
        if (checked == R.id.do_later_reason_waiting) {
            return "WAITING";
        }
        if (checked == R.id.do_later_reason_other) {
            return "OTHER";
        }
        return "";
    }

    private String reasonText() {
        if (reasonText == null || reasonText.getText() == null) {
            return "";
        }
        return reasonText.getText().toString().trim();
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (!actionChosen && listener != null) {
            listener.onDismissed();
        }
    }
}

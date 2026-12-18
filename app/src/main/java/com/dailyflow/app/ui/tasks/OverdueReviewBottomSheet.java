package com.dailyflow.app.ui.tasks;

import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskOverdueReviewEntity;
import com.dailyflow.app.data.model.OverdueReviewCandidate;
import com.dailyflow.app.utils.DateUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.time.LocalDate;

/**
 * One overdue decision at a time. The sheet is informational: it records the chosen
 * action and never deletes history. Dismissing it still records a review so the same
 * occurrence is not prompted again.
 */
public class OverdueReviewBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onReview(String action, LocalDate rescheduleTo, String priority,
                      String reasonCode, String explanation);

        void onDismissed(String reasonCode, String explanation);
    }

    private static final String ARG_TASK_ID = "arg_task_id";
    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_DATE = "arg_date";
    private static final String ARG_DAYS = "arg_days";

    private Listener listener;
    private ChipGroup reasonChips;
    private TextInputEditText explanationInput;
    private LocalDate occurrenceDate;
    private boolean actionChosen;

    public static OverdueReviewBottomSheet newInstance(OverdueReviewCandidate candidate) {
        OverdueReviewBottomSheet sheet = new OverdueReviewBottomSheet();
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_TASK_ID, candidate == null ? 0L : candidate.taskId);
        arguments.putString(ARG_TITLE, candidate == null ? "" : candidate.taskTitle);
        arguments.putString(ARG_DATE, candidate == null || candidate.occurrenceDate == null
                ? "" : candidate.occurrenceDate.toString());
        arguments.putLong(ARG_DAYS, candidate == null ? 0L : candidate.daysOverdue);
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
        return inflater.inflate(R.layout.bottom_sheet_overdue_review, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle arguments = getArguments();
        String title = arguments == null ? "" : arguments.getString(ARG_TITLE, "");
        String dateIso = arguments == null ? "" : arguments.getString(ARG_DATE, "");
        long days = arguments == null ? 0L : arguments.getLong(ARG_DAYS, 0L);
        occurrenceDate = DateUtils.parseDate(dateIso);
        if (occurrenceDate == null) {
            occurrenceDate = LocalDate.now().minusDays(1);
        }

        ((TextView) view.findViewById(R.id.overdue_review_subtitle)).setText(
                getString(R.string.overdue_review_subtitle, title,
                        DateUtils.formatMediumDate(occurrenceDate)));
        TextView daysLabel = view.findViewById(R.id.overdue_review_days);
        if (days > 0L) {
            daysLabel.setText(getResources().getQuantityString(
                    R.plurals.overdue_days_plural, (int) days, (int) days));
        } else {
            daysLabel.setVisibility(View.GONE);
        }

        reasonChips = view.findViewById(R.id.overdue_review_reason_chips);
        explanationInput = view.findViewById(R.id.overdue_review_explanation);

        view.findViewById(R.id.overdue_action_reschedule)
                .setOnClickListener(button -> pickRescheduleDate());
        view.findViewById(R.id.overdue_action_break_down)
                .setOnClickListener(button -> submit(
                        TaskOverdueReviewEntity.ACTION_BREAK_DOWN, null, null));
        view.findViewById(R.id.overdue_action_change_priority)
                .setOnClickListener(button -> pickPriority());
        view.findViewById(R.id.overdue_action_keep)
                .setOnClickListener(button -> submit(
                        TaskOverdueReviewEntity.ACTION_KEEP_OVERDUE, null, null));
        view.findViewById(R.id.overdue_action_cancel)
                .setOnClickListener(button -> confirmCancel());
    }

    private void pickRescheduleDate() {
        LocalDate today = LocalDate.now();
        LocalDate earliest = occurrenceDate.isBefore(today)
                ? today : occurrenceDate.plusDays(1);
        DatePickerDialog picker = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) -> {
                    LocalDate chosen = LocalDate.of(year, month + 1, dayOfMonth);
                    if (chosen.isBefore(earliest) || !chosen.isAfter(occurrenceDate)) {
                        Toast.makeText(requireContext(),
                                R.string.overdue_reschedule_invalid,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    submit(TaskOverdueReviewEntity.ACTION_RESCHEDULE, chosen, null);
                }, earliest.getYear(), earliest.getMonthValue() - 1,
                earliest.getDayOfMonth());
        picker.getDatePicker().setMinDate(earliest
                .atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli());
        picker.setTitle(getString(R.string.overdue_reschedule_title));
        picker.show();
    }

    private void pickPriority() {
        String[] labels = {
                getString(R.string.priority_low),
                getString(R.string.priority_normal),
                getString(R.string.priority_high)
        };
        String[] values = {
                TaskEntity.PRIORITY_LOW,
                TaskEntity.PRIORITY_NORMAL,
                TaskEntity.PRIORITY_HIGH
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.overdue_priority_title)
                .setItems(labels, (dialog, which) -> submit(
                        TaskOverdueReviewEntity.ACTION_CHANGE_PRIORITY,
                        null, values[which]))
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void confirmCancel() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.overdue_cancel_confirm_title)
                .setMessage(R.string.overdue_cancel_confirm_message)
                .setPositiveButton(R.string.overdue_action_cancel, (dialog, which) ->
                        submit(TaskOverdueReviewEntity.ACTION_CANCEL, null, null))
                .setNegativeButton(R.string.overdue_action_keep, null)
                .show();
    }

    private void submit(String action, LocalDate rescheduleTo, String priority) {
        actionChosen = true;
        if (listener != null) {
            listener.onReview(action, rescheduleTo, priority,
                    reasonCode(), explanation());
        }
        dismiss();
    }

    private String reasonCode() {
        int checked = reasonChips == null ? View.NO_ID : reasonChips.getCheckedChipId();
        if (checked == R.id.overdue_reason_no_time) {
            return "NO_TIME";
        }
        if (checked == R.id.overdue_reason_too_big) {
            return "TOO_BIG";
        }
        if (checked == R.id.overdue_reason_blocked) {
            return "BLOCKED";
        }
        if (checked == R.id.overdue_reason_priorities) {
            return "PRIORITIES_CHANGED";
        }
        if (checked == R.id.overdue_reason_forgot) {
            return "FORGOT";
        }
        if (checked == R.id.overdue_reason_other) {
            return "OTHER";
        }
        return "";
    }

    private String explanation() {
        if (explanationInput == null || explanationInput.getText() == null) {
            return "";
        }
        return explanationInput.getText().toString().trim();
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (!actionChosen && listener != null) {
            listener.onDismissed(reasonCode(), explanation());
        }
    }
}

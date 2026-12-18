package com.dailyflow.app.ui.reminders;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.utils.TaskLifecycleRules;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * Compact Stop chooser. The outcomes are deliberately distinct: dismissing only the
 * reminder, pausing the task, or cancelling the task. None of them deletes the task,
 * its occurrences, notes, sessions or history. Pause is only shown when the occurrence's
 * current lifecycle status allows it.
 */
public class StopReminderBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onDismissReminder();

        void onPauseTask();

        void onCancelTask();

        void onDismissed();
    }

    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_CAN_DISMISS = "arg_can_dismiss";
    private static final String ARG_CAN_PAUSE = "arg_can_pause";
    private static final String ARG_CAN_CANCEL = "arg_can_cancel";

    private Listener listener;
    private boolean actionChosen;

    public static StopReminderBottomSheet newInstance(String taskTitle, boolean canDismiss,
                                                      boolean canPause, boolean canCancel) {
        StopReminderBottomSheet sheet = new StopReminderBottomSheet();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_TITLE, taskTitle == null ? "" : taskTitle);
        arguments.putBoolean(ARG_CAN_DISMISS, canDismiss);
        arguments.putBoolean(ARG_CAN_PAUSE, canPause);
        arguments.putBoolean(ARG_CAN_CANCEL, canCancel);
        sheet.setArguments(arguments);
        return sheet;
    }

    /** Pause is only a valid Stop outcome when the approved lifecycle allows it. */
    public static boolean canPause(String status) {
        return TaskLifecycleRules.canTransition(status, TaskLifecycleRules.ACTION_PAUSE);
    }

    /** Cancel is valid for every open occurrence and never deletes history. */
    public static boolean canCancel(String status) {
        return TaskLifecycleRules.canTransition(status, TaskLifecycleRules.ACTION_CANCEL);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_stop_reminder, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle arguments = getArguments();
        String title = arguments == null ? "" : arguments.getString(ARG_TITLE, "");
        boolean canDismiss = arguments == null || arguments.getBoolean(ARG_CAN_DISMISS, true);
        boolean canPause = arguments == null || arguments.getBoolean(ARG_CAN_PAUSE, true);
        boolean canCancel = arguments == null || arguments.getBoolean(ARG_CAN_CANCEL, true);
        ((TextView) view.findViewById(R.id.stop_subtitle))
                .setText(getString(R.string.stop_subtitle, title));

        // Only outcomes the approved lifecycle can actually apply are offered. A To Do
        // occurrence cannot pause, and a terminal occurrence cannot cancel.
        view.findViewById(R.id.stop_dismiss_reminder)
                .setVisibility(canDismiss ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.stop_pause_task)
                .setVisibility(canPause ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.stop_cancel_task)
                .setVisibility(canCancel ? View.VISIBLE : View.GONE);

        view.findViewById(R.id.stop_dismiss_reminder).setOnClickListener(button -> {
            actionChosen = true;
            if (listener != null) {
                listener.onDismissReminder();
            }
            dismiss();
        });
        view.findViewById(R.id.stop_pause_task).setOnClickListener(button -> {
            actionChosen = true;
            if (listener != null) {
                listener.onPauseTask();
            }
            dismiss();
        });
        view.findViewById(R.id.stop_cancel_task).setOnClickListener(button -> {
            actionChosen = true;
            if (listener != null) {
                listener.onCancelTask();
            }
            dismiss();
        });
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (!actionChosen && listener != null) {
            listener.onDismissed();
        }
    }
}

package com.dailyflow.app.ui.tasks;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.TaskNoteEntity;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Fast typed-note entry: one text field, a type chip row and Save. The note is optional
 * and never blocks a lifecycle action.
 */
public class TaskNoteBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onSaveNote(String type, String content);
    }

    private static final String ARG_TASK_ID = "arg_task_id";
    private static final String ARG_DATE = "arg_date";

    private Listener listener;
    private ChipGroup typeChips;
    private TextInputEditText contentInput;

    public static TaskNoteBottomSheet newInstance(long taskId, String occurrenceDate) {
        TaskNoteBottomSheet sheet = new TaskNoteBottomSheet();
        Bundle arguments = new Bundle();
        arguments.putLong(ARG_TASK_ID, taskId);
        arguments.putString(ARG_DATE, occurrenceDate == null ? "" : occurrenceDate);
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
        return inflater.inflate(R.layout.bottom_sheet_task_note, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        typeChips = view.findViewById(R.id.note_type_chips);
        contentInput = view.findViewById(R.id.note_content_input);
        view.findViewById(R.id.note_save).setOnClickListener(button -> save());
    }

    private void save() {
        String content = contentInput == null || contentInput.getText() == null
                ? "" : contentInput.getText().toString().trim();
        if (content.isEmpty()) {
            Toast.makeText(requireContext(), R.string.note_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        if (listener != null) {
            listener.onSaveNote(selectedType(), content);
        }
        dismiss();
    }

    private String selectedType() {
        int checked = typeChips == null ? View.NO_ID : typeChips.getCheckedChipId();
        if (checked == R.id.note_type_blocker) {
            return TaskNoteEntity.TYPE_BLOCKER;
        }
        if (checked == R.id.note_type_important) {
            return TaskNoteEntity.TYPE_IMPORTANT;
        }
        if (checked == R.id.note_type_delay) {
            return TaskNoteEntity.TYPE_DELAY_REASON;
        }
        if (checked == R.id.note_type_next_action) {
            return TaskNoteEntity.TYPE_NEXT_ACTION;
        }
        if (checked == R.id.note_type_completion) {
            return TaskNoteEntity.TYPE_COMPLETION;
        }
        return TaskNoteEntity.TYPE_PROGRESS;
    }

    /** The occurrence the note belongs to, or empty when it is task-wide. */
    public String occurrenceDate() {
        return getArguments() == null ? "" : getArguments().getString(ARG_DATE, "");
    }
}

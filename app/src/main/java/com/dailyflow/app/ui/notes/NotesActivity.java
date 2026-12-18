package com.dailyflow.app.ui.notes;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.viewmodel.NotesViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.time.LocalDate;

public class NotesActivity extends AppCompatActivity {

    private NotesViewModel viewModel;
    private TextInputEditText noteInput;
    private TextView dateLabel;
    private TextView statusLabel;

    private LocalDate currentDate = LocalDate.now();
    private boolean dirty;
    private boolean loadingText;
    private boolean awaitingLoad = true;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notes);
        ThemeManager.applySystemBars(this);
        viewModel = new ViewModelProvider(this).get(NotesViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.notes_toolbar);
        toolbar.setNavigationOnClickListener(view -> finish());

        noteInput = findViewById(R.id.note_input);
        dateLabel = findViewById(R.id.notes_date);
        statusLabel = findViewById(R.id.notes_status);

        updateDateLabel();

        noteInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!loadingText) {
                    dirty = true;
                    statusLabel.setText("");
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        findViewById(R.id.btn_prev_day).setOnClickListener(view ->
                moveDate(-1));
        findViewById(R.id.btn_next_day).setOnClickListener(view ->
                moveDate(1));
        findViewById(R.id.btn_today_note).setOnClickListener(view -> {
            if (!LocalDate.now().equals(currentDate)) {
                saveIfDirty();
                currentDate = LocalDate.now();
                awaitingLoad = true;
                updateDateLabel();
                viewModel.selectDate(currentDate);
            }
        });
        findViewById(R.id.btn_save_note).setOnClickListener(view -> saveIfDirty());
        findViewById(R.id.btn_delete_note).setOnClickListener(view -> confirmDelete());

        viewModel.getNote().observe(this, this::bindNote);
        viewModel.getSaveState().observe(this, state -> {
            if (state != null) {
                statusLabel.setText(state);
            }
        });
    }

    private void moveDate(int delta) {
        saveIfDirty();
        currentDate = currentDate.plusDays(delta);
        awaitingLoad = true;
        updateDateLabel();
        viewModel.selectDate(currentDate);
    }

    private void updateDateLabel() {
        dateLabel.setText(DateUtils.formatFullDate(currentDate));
    }

    private void bindNote(DailyNoteEntity note) {
        if (note != null && !currentDate.toString().equals(note.date)) {
            return;
        }
        String content = note == null ? "" : note.content;
        if (awaitingLoad || (!dirty && !content.equals(text()))) {
            loadingText = true;
            noteInput.setText(content);
            if (content.length() > 0) {
                noteInput.setSelection(content.length());
            }
            loadingText = false;
            dirty = false;
            awaitingLoad = false;
        }
    }

    private String text() {
        Editable editable = noteInput.getText();
        return editable == null ? "" : editable.toString();
    }

    private void saveIfDirty() {
        if (!dirty) {
            return;
        }
        viewModel.save(text());
        dirty = false;
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_note_title)
                .setMessage(getString(R.string.delete_note_message,
                        DateUtils.formatMediumDate(currentDate)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    viewModel.delete();
                    dirty = false;
                    loadingText = true;
                    noteInput.setText("");
                    loadingText = false;
                })
                .show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveIfDirty();
    }
}

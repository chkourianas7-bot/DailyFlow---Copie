package com.dailyflow.app.ui.reading;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;
import com.dailyflow.app.utils.ThemeManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;

public class ReadingNoteActivity extends AppCompatActivity {

    public static final String EXTRA_BOOK_ID = "extra_reading_book_id";
    public static final String EXTRA_NOTE_ID = "extra_reading_note_id";

    private ReadingRepository repository;
    private long bookId;
    private long noteId;
    private long loadedCreatedAtId;
    private String createdAt = "";
    private TextInputEditText pageInput;
    private TextInputEditText contentInput;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reading_note);
        ThemeManager.applySystemBars(this);

        repository = ReadingRepository.getInstance(this);
        bookId = getIntent().getLongExtra(EXTRA_BOOK_ID, 0L);
        noteId = getIntent().getLongExtra(EXTRA_NOTE_ID, 0L);
        if (bookId <= 0) {
            finish();
            return;
        }

        MaterialToolbar toolbar = findViewById(R.id.note_toolbar);
        toolbar.setTitle(noteId > 0 ? R.string.reading_edit_note : R.string.reading_note_title);
        toolbar.setNavigationOnClickListener(view -> finish());

        pageInput = findViewById(R.id.note_page_input);
        contentInput = findViewById(R.id.note_content_input);
        findViewById(R.id.btn_save_note).setOnClickListener(view -> save());

        if (noteId > 0) {
            repository.getNote(noteId, new Callback<ReadingNoteEntity>() {
                @Override
                public void onSuccess(ReadingNoteEntity result) {
                    bookId = result.bookId;
                    loadedCreatedAtId = result.id;
                    createdAt = result.createdAt;
                    pageInput.setText(result.pageNumber == 0
                            ? "" : String.valueOf(result.pageNumber));
                    contentInput.setText(result.content);
                    contentInput.setSelection(contentInput.getText() == null
                            ? 0 : contentInput.getText().length());
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(ReadingNoteActivity.this, message,
                            Toast.LENGTH_LONG).show();
                    finish();
                }
            });
        }
    }

    private void save() {
        ReadingNoteEntity note = new ReadingNoteEntity();
        note.id = noteId;
        note.bookId = bookId;
        note.pageNumber = parse(pageInput);
        note.content = contentInput.getText() == null
                ? "" : contentInput.getText().toString();
        note.createdAt = createdAt;

        repository.saveNote(note, new Callback<ReadingNoteEntity>() {
            @Override
            public void onSuccess(ReadingNoteEntity result) {
                Toast.makeText(ReadingNoteActivity.this, R.string.reading_note_saved,
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(ReadingNoteActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static int parse(TextInputEditText input) {
        String value = input.getText() == null ? "" : input.getText().toString().trim();
        if (value.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(value));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}

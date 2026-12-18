package com.dailyflow.app.ui.reading;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;
import com.dailyflow.app.utils.DateUtils;
import com.dailyflow.app.utils.ThemeManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ReadingSessionActivity extends AppCompatActivity {

    public static final String EXTRA_BOOK_ID = "extra_reading_book_id";
    public static final String EXTRA_SESSION_ID = "extra_reading_session_id";

    private ReadingRepository repository;
    private final List<ReadingBookEntity> books = new ArrayList<>();
    private long selectedBookId;
    private long sessionId;
    private LocalDate date = LocalDate.now();
    private boolean booksLoaded;
    private boolean sessionLoaded;
    private boolean editing;

    private TextInputLayout bookLayout;
    private MaterialAutoCompleteTextView bookInput;
    private MaterialButton dateButton;
    private TextInputEditText startInput;
    private TextInputEditText endInput;
    private TextInputEditText durationInput;
    private TextInputEditText notesInput;
    private ReadingSessionEntity loaded;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reading_session);
        ThemeManager.applySystemBars(this);

        repository = ReadingRepository.getInstance(this);
        selectedBookId = getIntent().getLongExtra(EXTRA_BOOK_ID, 0L);
        sessionId = getIntent().getLongExtra(EXTRA_SESSION_ID, 0L);
        editing = sessionId > 0;

        MaterialToolbar toolbar = findViewById(R.id.session_toolbar);
        toolbar.setTitle(editing ? R.string.reading_edit_session : R.string.reading_session_title);
        toolbar.setNavigationOnClickListener(view -> finish());

        bookLayout = findViewById(R.id.session_book_layout);
        bookInput = findViewById(R.id.session_book_input);
        dateButton = findViewById(R.id.btn_session_date);
        startInput = findViewById(R.id.session_start_page);
        endInput = findViewById(R.id.session_end_page);
        durationInput = findViewById(R.id.session_duration);
        notesInput = findViewById(R.id.session_notes_input);

        bookInput.setOnClickListener(view -> bookInput.showDropDown());
        bookInput.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < books.size()) {
                selectedBookId = books.get(position).id;
                startInput.setText("");
                endInput.setText("");
                updatePagesLabel();
                prefillStartPage();
            }
        });

        dateButton.setOnClickListener(view -> pickDate());
        updateDateButton();

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                updatePagesLabel();
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        };
        startInput.addTextChangedListener(watcher);
        endInput.addTextChangedListener(watcher);

        findViewById(R.id.btn_save_session).setOnClickListener(view -> save());
        updatePagesLabel();

        repository.getBooks(new Callback<List<ReadingBookEntity>>() {
            @Override
            public void onSuccess(List<ReadingBookEntity> result) {
                books.addAll(result);
                booksLoaded = true;
                bindBooks();
                maybeApply();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(ReadingSessionActivity.this, message, Toast.LENGTH_LONG).show();
                finish();
            }
        });

        if (editing) {
            repository.getSession(sessionId, new Callback<ReadingSessionEntity>() {
                @Override
                public void onSuccess(ReadingSessionEntity result) {
                    loaded = result;
                    sessionLoaded = true;
                    maybeApply();
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(ReadingSessionActivity.this, message,
                            Toast.LENGTH_LONG).show();
                    finish();
                }
            });
        }
    }

    private void bindBooks() {
        String[] labels = new String[books.size()];
        for (int i = 0; i < books.size(); i++) {
            ReadingBookEntity book = books.get(i);
            labels[i] = book.author == null || book.author.trim().isEmpty()
                    ? book.title : book.title + " · " + book.author;
        }
        bookInput.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, labels));
        selectBook(selectedBookId);
    }

    private void selectBook(long bookId) {
        for (int i = 0; i < books.size(); i++) {
            if (books.get(i).id == bookId) {
                selectedBookId = bookId;
                bookInput.setText(bookInput.getAdapter().getItem(i).toString(), false);
                return;
            }
        }
        if (!books.isEmpty() && selectedBookId == 0) {
            selectedBookId = books.get(0).id;
            bookInput.setText(bookInput.getAdapter().getItem(0).toString(), false);
        }
    }

    private void maybeApply() {
        if (!booksLoaded) {
            return;
        }
        if (editing && !sessionLoaded) {
            return;
        }
        if (editing && loaded != null) {
            selectedBookId = loaded.bookId;
            selectBook(selectedBookId);
            bookInput.setEnabled(false);
            bookLayout.setEnabled(false);
            date = DateUtils.parseDateOr(loaded.date, LocalDate.now());
            updateDateButton();
            startInput.setText(String.valueOf(loaded.startPage));
            endInput.setText(String.valueOf(loaded.endPage));
            durationInput.setText(String.valueOf(loaded.durationMinutes));
            notesInput.setText(loaded.notes);
            updatePagesLabel();
            return;
        }
        selectBook(selectedBookId);
        prefillStartPage();
    }

    private void prefillStartPage() {
        if (editing || selectedBookId <= 0) {
            return;
        }
        final long requestedBookId = selectedBookId;
        repository.getCurrentPage(requestedBookId, new Callback<Integer>() {
            @Override
            public void onSuccess(Integer result) {
                if (selectedBookId != requestedBookId) {
                    return;
                }
                if (startInput.getText() == null || startInput.getText().toString().trim().isEmpty()) {
                    startInput.setText(String.valueOf(result));
                }
                if (endInput.getText() == null || endInput.getText().toString().trim().isEmpty()) {
                    endInput.setText(String.valueOf(result));
                }
                updatePagesLabel();
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void pickDate() {
        DatePickerDialog dialog = new DatePickerDialog(this,
                (view, year, month, day) -> {
                    date = LocalDate.of(year, month + 1, day);
                    if (date.isAfter(LocalDate.now())) {
                        date = LocalDate.now();
                    }
                    updateDateButton();
                },
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void updateDateButton() {
        dateButton.setText(DateUtils.formatFullDate(date));
    }

    private void updatePagesLabel() {
        int start = parse(startInput);
        int end = parse(endInput);
        int pages = Math.max(0, end - start);
        ((android.widget.TextView) findViewById(R.id.session_pages_label)).setText(
                getString(R.string.reading_pages_read_calc, pages));
    }

    private void save() {
        if (selectedBookId <= 0) {
            Toast.makeText(this, R.string.reading_error_book_missing, Toast.LENGTH_LONG).show();
            return;
        }
        ReadingSessionEntity session = new ReadingSessionEntity();
        session.id = sessionId;
        session.bookId = selectedBookId;
        session.date = DateUtils.toIso(date);
        session.startPage = parse(startInput);
        session.endPage = parse(endInput);
        session.durationMinutes = parse(durationInput);
        session.notes = notesInput.getText() == null ? "" : notesInput.getText().toString();

        repository.saveSession(session, new Callback<ReadingSessionEntity>() {
            @Override
            public void onSuccess(ReadingSessionEntity result) {
                Toast.makeText(ReadingSessionActivity.this, R.string.reading_session_saved,
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(ReadingSessionActivity.this, message, Toast.LENGTH_LONG).show();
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

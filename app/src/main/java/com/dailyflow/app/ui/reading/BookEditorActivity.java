package com.dailyflow.app.ui.reading;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;
import com.dailyflow.app.utils.ReadingUi;
import com.dailyflow.app.utils.ThemeManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class BookEditorActivity extends AppCompatActivity {

    public static final String EXTRA_BOOK_ID = "extra_reading_book_id";

    private ReadingRepository repository;
    private long bookId;
    private String coverUri = "";
    private String status = ReadingBookEntity.STATUS_PLANNED;
    private boolean populated;
    private ReadingBookEntity loaded;

    private TextInputLayout titleLayout;
    private TextInputEditText titleInput;
    private TextInputEditText authorInput;
    private TextInputEditText categoryInput;
    private TextInputEditText totalInput;
    private TextInputEditText startInput;
    private MaterialButtonToggleGroup statusGroup;
    private MaterialButton removeCover;
    private ImageView coverImage;
    private TextView coverInitial;
    private ActivityResultLauncher<String[]> coverPicker;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_book_editor);
        ThemeManager.applySystemBars(this);

        repository = ReadingRepository.getInstance(this);
        bookId = getIntent().getLongExtra(EXTRA_BOOK_ID, 0L);

        MaterialToolbar toolbar = findViewById(R.id.book_editor_toolbar);
        toolbar.setTitle(bookId > 0 ? R.string.reading_edit_book : R.string.reading_add_book);
        toolbar.setNavigationOnClickListener(view -> finish());

        titleLayout = findViewById(R.id.book_title_layout);
        titleInput = findViewById(R.id.book_title_input);
        authorInput = findViewById(R.id.book_author_input);
        categoryInput = findViewById(R.id.book_category_input);
        totalInput = findViewById(R.id.book_total_pages_input);
        startInput = findViewById(R.id.book_start_page_input);
        statusGroup = findViewById(R.id.book_status_group);
        removeCover = findViewById(R.id.btn_remove_cover);
        coverImage = findViewById(R.id.editor_cover_image);
        coverInitial = findViewById(R.id.editor_cover_initial);

        coverPicker = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), uri -> {
                    if (uri == null) {
                        return;
                    }
                    try {
                        getContentResolver().takePersistableUriPermission(uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {
                    }
                    coverUri = uri.toString();
                    refreshCover();
                });

        findViewById(R.id.btn_pick_cover).setOnClickListener(view ->
                coverPicker.launch(new String[]{"image/*"}));
        removeCover.setOnClickListener(view -> {
            coverUri = "";
            refreshCover();
        });

        statusGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            if (checkedId == R.id.book_status_reading) {
                status = ReadingBookEntity.STATUS_READING;
            } else if (checkedId == R.id.book_status_completed) {
                status = ReadingBookEntity.STATUS_COMPLETED;
            } else if (checkedId == R.id.book_status_paused) {
                status = ReadingBookEntity.STATUS_PAUSED;
            } else {
                status = ReadingBookEntity.STATUS_PLANNED;
            }
        });

        titleInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (coverUri.isEmpty()) {
                    refreshCover();
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        findViewById(R.id.btn_save_book).setOnClickListener(view -> save());
        refreshCover();

        if (bookId > 0) {
            repository.observeBook(bookId).observe(this, book -> {
                if (book == null || populated) {
                    return;
                }
                populated = true;
                loaded = book;
                populate(book);
            });
        }
    }

    private void populate(ReadingBookEntity book) {
        titleInput.setText(book.title);
        authorInput.setText(book.author);
        categoryInput.setText(book.category);
        totalInput.setText(book.totalPages == 0 ? "" : String.valueOf(book.totalPages));
        startInput.setText(book.startPage == 0 ? "" : String.valueOf(book.startPage));
        coverUri = book.coverUri == null ? "" : book.coverUri;
        status = book.status;
        checkStatus(book.status);
        refreshCover();
    }

    private void checkStatus(String value) {
        int id;
        if (ReadingBookEntity.STATUS_READING.equals(value)) {
            id = R.id.book_status_reading;
        } else if (ReadingBookEntity.STATUS_COMPLETED.equals(value)) {
            id = R.id.book_status_completed;
        } else if (ReadingBookEntity.STATUS_PAUSED.equals(value)) {
            id = R.id.book_status_paused;
        } else {
            id = R.id.book_status_planned;
        }
        statusGroup.check(id);
    }

    private void refreshCover() {
        ReadingBookEntity preview = new ReadingBookEntity();
        preview.title = text(titleInput);
        preview.coverUri = coverUri;
        ReadingUi.bindCover(this, coverImage, coverInitial, preview);
        removeCover.setVisibility(coverUri.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void save() {
        String title = text(titleInput);
        if (title.isEmpty()) {
            titleLayout.setError(getString(R.string.reading_error_title));
            return;
        }
        titleLayout.setError(null);

        ReadingBookEntity book = new ReadingBookEntity();
        book.id = bookId;
        book.title = title;
        book.author = text(authorInput);
        book.category = text(categoryInput);
        book.coverUri = coverUri;
        book.totalPages = parse(totalInput);
        book.startPage = parse(startInput);
        book.status = status;
        if (loaded != null) {
            book.createdAt = loaded.createdAt;
        }

        repository.saveBook(book, new Callback<ReadingBookEntity>() {
            @Override
            public void onSuccess(ReadingBookEntity result) {
                Toast.makeText(BookEditorActivity.this, R.string.reading_book_saved,
                        Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(BookEditorActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static int parse(TextInputEditText input) {
        String value = text(input);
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

package com.dailyflow.app.ui.reading;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.model.BookProgress;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.ui.adapters.ReadingNoteAdapter;
import com.dailyflow.app.ui.adapters.ReadingSessionAdapter;
import com.dailyflow.app.utils.ReadingStatsEngine;
import com.dailyflow.app.utils.ReadingUi;
import com.dailyflow.app.utils.ThemeManager;
import com.dailyflow.app.utils.UiUtils;
import com.dailyflow.app.viewmodel.BookDetailViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.Collections;
import java.util.List;

public class BookDetailActivity extends AppCompatActivity
        implements ReadingSessionAdapter.Listener, ReadingNoteAdapter.Listener {

    public static final String EXTRA_BOOK_ID = "extra_reading_book_id";

    private BookDetailViewModel viewModel;
    private ReadingSessionAdapter sessionAdapter;
    private ReadingNoteAdapter noteAdapter;
    private long bookId;
    private ReadingBookEntity book;
    private List<ReadingSessionEntity> sessions = Collections.emptyList();
    private MaterialToolbar toolbar;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_book_detail);
        ThemeManager.applySystemBars(this);

        bookId = getIntent().getLongExtra(EXTRA_BOOK_ID, 0L);
        if (bookId <= 0) {
            finish();
            return;
        }
        viewModel = new ViewModelProvider(this).get(BookDetailViewModel.class);

        toolbar = findViewById(R.id.book_toolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        toolbar.inflateMenu(R.menu.menu_book_detail);
        toolbar.setOnMenuItemClickListener(this::onMenuItem);

        RecyclerView sessionsRecycler = findViewById(R.id.detail_sessions_recycler);
        sessionAdapter = new ReadingSessionAdapter(this);
        sessionsRecycler.setLayoutManager(new LinearLayoutManager(this));
        sessionsRecycler.setAdapter(sessionAdapter);
        sessionsRecycler.setNestedScrollingEnabled(false);

        RecyclerView notesRecycler = findViewById(R.id.detail_notes_recycler);
        noteAdapter = new ReadingNoteAdapter(this);
        notesRecycler.setLayoutManager(new LinearLayoutManager(this));
        notesRecycler.setAdapter(noteAdapter);
        notesRecycler.setNestedScrollingEnabled(false);

        findViewById(R.id.btn_log_session).setOnClickListener(view ->
                openSessionEditor(0L));
        findViewById(R.id.btn_add_note).setOnClickListener(view ->
                openNoteEditor(0L));

        viewModel.observeBook(bookId).observe(this, value -> {
            if (value == null) {
                return;
            }
            book = value;
            bindBook(value);
            bindProgress(ReadingStatsEngine.bookProgress(value, sessions));
        });
        viewModel.observeSessions(bookId).observe(this, this::bindSessions);
        viewModel.observeNotes(bookId).observe(this, this::bindNotes);
    }

    private boolean onMenuItem(MenuItem item) {
        if (item.getItemId() == R.id.action_edit_book) {
            openBookEditor();
            return true;
        }
        if (item.getItemId() == R.id.action_delete_book) {
            confirmDeleteBook();
            return true;
        }
        return false;
    }

    private void bindBook(ReadingBookEntity value) {
        toolbar.setTitle(value.title);
        ((TextView) findViewById(R.id.detail_title)).setText(value.title);
        TextView author = findViewById(R.id.detail_author);
        if (value.author == null || value.author.trim().isEmpty()) {
            author.setVisibility(View.GONE);
        } else {
            author.setVisibility(View.VISIBLE);
            author.setText(value.author);
        }
        TextView category = findViewById(R.id.detail_category);
        if (value.category == null || value.category.trim().isEmpty()) {
            category.setVisibility(View.GONE);
        } else {
            category.setVisibility(View.VISIBLE);
            category.setText(value.category);
            category.setBackground(androidx.core.content.ContextCompat.getDrawable(
                    this, R.drawable.bg_pill));
        }
        ReadingUi.styleStatus(this, findViewById(R.id.detail_status), value.status);
        ReadingUi.bindCover(this, findViewById(R.id.detail_cover),
                findViewById(R.id.detail_initial), value);
    }

    private void bindSessions(List<ReadingSessionEntity> sessions) {
        List<ReadingSessionEntity> safe = sessions == null
                ? java.util.Collections.emptyList() : sessions;
        this.sessions = safe;
        sessionAdapter.submit(safe);
        findView(R.id.detail_sessions_empty).setVisibility(
                safe.isEmpty() ? View.VISIBLE : View.GONE);
        TextView count = findViewById(R.id.detail_session_count);
        count.setText(getString(R.string.reading_sessions_count, safe.size()));

        if (book != null) {
            bindProgress(ReadingStatsEngine.bookProgress(book, safe));
        }
    }

    private void bindProgress(BookProgress progress) {
        if (progress == null) {
            return;
        }
        ((TextView) findViewById(R.id.detail_percent)).setText(
                getString(R.string.reading_percent, progress.percent));
        LinearProgressIndicator bar = findViewById(R.id.detail_progress);
        UiUtils.setProgress(bar, progress.percent);
        TextView pages = findViewById(R.id.detail_pages);
        pages.setText(getString(R.string.reading_pages_sessions,
                ReadingUi.pagesLabel(this, progress.currentPage,
                        progress.book.totalPages, progress.pagesRead),
                getString(R.string.reading_sessions_count, progress.sessionCount)));
    }

    private void bindNotes(List<ReadingNoteEntity> notes) {
        List<ReadingNoteEntity> safe = notes == null
                ? java.util.Collections.emptyList() : notes;
        noteAdapter.submit(safe);
        findViewById(R.id.detail_notes_empty).setVisibility(
                safe.isEmpty() ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.detail_note_count)).setText(
                String.valueOf(safe.size()));
    }

    @Override
    public void onSessionClick(ReadingSessionEntity session) {
        openSessionEditor(session.id);
    }

    @Override
    public void onSessionDelete(ReadingSessionEntity session) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reading_delete_session)
                .setMessage(R.string.reading_delete_session_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        viewModel.deleteSession(session.id, new Callback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                Toast.makeText(BookDetailActivity.this,
                                        R.string.reading_session_deleted,
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(BookDetailActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    @Override
    public void onNoteClick(ReadingNoteEntity note) {
        openNoteEditor(note.id);
    }

    @Override
    public void onNoteDelete(ReadingNoteEntity note) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reading_delete_note)
                .setMessage(R.string.reading_delete_note_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        viewModel.deleteNote(note.id, new Callback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                Toast.makeText(BookDetailActivity.this,
                                        R.string.reading_note_deleted,
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(BookDetailActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    private void openSessionEditor(long sessionId) {
        Intent intent = new Intent(this, ReadingSessionActivity.class);
        intent.putExtra(ReadingSessionActivity.EXTRA_BOOK_ID, bookId);
        if (sessionId > 0) {
            intent.putExtra(ReadingSessionActivity.EXTRA_SESSION_ID, sessionId);
        }
        startActivity(intent);
    }

    private void openNoteEditor(long noteId) {
        Intent intent = new Intent(this, ReadingNoteActivity.class);
        intent.putExtra(ReadingNoteActivity.EXTRA_BOOK_ID, bookId);
        if (noteId > 0) {
            intent.putExtra(ReadingNoteActivity.EXTRA_NOTE_ID, noteId);
        }
        startActivity(intent);
    }

    private void openBookEditor() {
        Intent intent = new Intent(this, BookEditorActivity.class);
        intent.putExtra(BookEditorActivity.EXTRA_BOOK_ID, bookId);
        startActivity(intent);
    }

    private void confirmDeleteBook() {
        if (book == null) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reading_delete_book)
                .setMessage(getString(R.string.reading_delete_book_message, book.title))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        viewModel.deleteBook(bookId, new Callback<Void>() {
                            @Override
                            public void onSuccess(Void result) {
                                Toast.makeText(BookDetailActivity.this,
                                        R.string.reading_book_deleted,
                                        Toast.LENGTH_SHORT).show();
                                finish();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(BookDetailActivity.this, message,
                                        Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    private View findView(int id) {
        return findViewById(id);
    }
}

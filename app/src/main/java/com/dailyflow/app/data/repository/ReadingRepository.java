package com.dailyflow.app.data.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.dao.ReadingBookDao;
import com.dailyflow.app.data.dao.ReadingGoalDao;
import com.dailyflow.app.data.dao.ReadingNoteDao;
import com.dailyflow.app.data.dao.ReadingSessionDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingGoalEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.utils.DateUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Single write path for the reading tracker. Progress is never stored on a book:
 * it is recomputed from the session rows, so invalid ranges are rejected here
 * instead of silently corrupting the library.
 */
public class ReadingRepository {

    private static volatile ReadingRepository instance;

    private final Context appContext;
    private final AppDatabase database;
    private final ReadingBookDao bookDao;
    private final ReadingSessionDao sessionDao;
    private final ReadingNoteDao noteDao;
    private final ReadingGoalDao goalDao;

    private ReadingRepository(Context context) {
        appContext = context.getApplicationContext();
        database = AppDatabase.getInstance(appContext);
        bookDao = database.readingBookDao();
        sessionDao = database.readingSessionDao();
        noteDao = database.readingNoteDao();
        goalDao = database.readingGoalDao();
    }

    public static ReadingRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (ReadingRepository.class) {
                if (instance == null) {
                    instance = new ReadingRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<List<ReadingBookEntity>> observeBooks() {
        return bookDao.observeAll();
    }

    public LiveData<ReadingBookEntity> observeBook(long bookId) {
        return bookDao.observeById(bookId);
    }

    public LiveData<List<ReadingSessionEntity>> observeSessions() {
        return sessionDao.observeAll();
    }

    public LiveData<List<ReadingSessionEntity>> observeSessions(long bookId) {
        return sessionDao.observeForBook(bookId);
    }

    public LiveData<List<ReadingNoteEntity>> observeNotes(long bookId) {
        return noteDao.observeForBook(bookId);
    }

    public LiveData<List<ReadingGoalEntity>> observeGoals() {
        return goalDao.observeAll();
    }

    public void getBooks(Callback<List<ReadingBookEntity>> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<ReadingBookEntity> books = bookDao.getAllSync();
            post(() -> callback.onSuccess(
                    books == null ? new ArrayList<>() : books));
        });
    }

    public void getSession(long sessionId, Callback<ReadingSessionEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingSessionEntity session = sessionDao.getByIdSync(sessionId);
            post(() -> {
                if (session == null) {
                    callback.onError(appContext.getString(
                            R.string.reading_error_session_missing));
                } else {
                    callback.onSuccess(session);
                }
            });
        });
    }

    public void getNote(long noteId, Callback<ReadingNoteEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingNoteEntity note = noteDao.getByIdSync(noteId);
            post(() -> {
                if (note == null) {
                    callback.onError(appContext.getString(
                            R.string.reading_error_note_missing));
                } else {
                    callback.onSuccess(note);
                }
            });
        });
    }

    /** Derived page after the last recorded session; used to prefill a new session. */
    public void getCurrentPage(long bookId, Callback<Integer> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingBookEntity book = bookDao.getByIdSync(bookId);
            if (book == null) {
                post(() -> callback.onError(appContext.getString(
                        R.string.reading_error_book_missing)));
                return;
            }
            Integer maxEnd = sessionDao.maxEndPageSync(bookId);
            int current = Math.max(book.startPage, maxEnd == null ? 0 : maxEnd);
            post(() -> callback.onSuccess(current));
        });
    }

    public void saveBook(ReadingBookEntity book, Callback<ReadingBookEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            String title = book.title == null ? "" : book.title.trim();
            if (title.isEmpty()) {
                postError(callback, appContext.getString(R.string.reading_error_title));
                return;
            }
            if (book.totalPages < 0) {
                postError(callback, appContext.getString(R.string.reading_error_total_pages));
                return;
            }
            if (book.startPage < 0) {
                postError(callback, appContext.getString(R.string.reading_error_start_page));
                return;
            }
            if (book.totalPages > 0 && book.startPage > book.totalPages) {
                postError(callback, appContext.getString(R.string.reading_error_start_page));
                return;
            }
            ReadingBookEntity existing = book.id > 0 ? bookDao.getByIdSync(book.id) : null;
            if (book.id > 0 && existing == null) {
                postError(callback, appContext.getString(R.string.reading_error_book_missing));
                return;
            }
            if (existing != null && book.totalPages > 0) {
                Integer maxEnd = sessionDao.maxEndPageSync(book.id);
                if (maxEnd != null && maxEnd > book.totalPages) {
                    postError(callback, appContext.getString(R.string.reading_error_page_range));
                    return;
                }
            }
            if (!isKnownStatus(book.status)) {
                book.status = ReadingBookEntity.STATUS_PLANNED;
            }
            book.title = title;
            book.author = book.author == null ? "" : book.author.trim();
            book.category = book.category == null ? "" : book.category.trim();
            book.coverUri = book.coverUri == null ? "" : book.coverUri;
            book.updatedAt = DateUtils.nowIsoDateTime();

            if (existing == null) {
                book.createdAt = DateUtils.nowIsoDateTime();
                book.id = bookDao.insert(book);
            } else {
                book.createdAt = existing.createdAt;
                bookDao.update(book);
            }
            post(() -> callback.onSuccess(book));
        });
    }

    public void deleteBook(long bookId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            bookDao.deleteById(bookId);
            post(() -> callback.onSuccess(null));
        });
    }

    public void saveSession(ReadingSessionEntity session,
                            Callback<ReadingSessionEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingBookEntity book = bookDao.getByIdSync(session.bookId);
            if (book == null) {
                postError(callback, appContext.getString(R.string.reading_error_book_missing));
                return;
            }
            LocalDate date = DateUtils.parseDate(session.date);
            if (date == null) {
                postError(callback, appContext.getString(R.string.invalid_date));
                return;
            }
            if (date.isAfter(LocalDate.now())) {
                postError(callback, appContext.getString(R.string.reading_error_future_date));
                return;
            }
            if (session.startPage < 0 || session.endPage < 0) {
                postError(callback, appContext.getString(R.string.reading_error_page_range));
                return;
            }
            if (session.endPage <= session.startPage) {
                postError(callback, appContext.getString(R.string.reading_error_page_order));
                return;
            }
            if (book.totalPages > 0 && session.endPage > book.totalPages) {
                postError(callback, appContext.getString(R.string.reading_error_page_range));
                return;
            }
            if (session.durationMinutes <= 0) {
                postError(callback, appContext.getString(R.string.reading_error_duration));
                return;
            }
            ReadingSessionEntity duplicate = sessionDao.findDuplicateSync(
                    session.bookId, session.date, session.startPage, session.endPage,
                    session.id);
            if (duplicate != null) {
                postError(callback, appContext.getString(R.string.reading_error_duplicate));
                return;
            }
            ReadingSessionEntity overlap = sessionDao.findOverlapSync(
                    session.bookId, session.startPage, session.endPage, session.id);
            if (overlap != null) {
                postError(callback, appContext.getString(R.string.reading_error_overlap));
                return;
            }

            session.date = DateUtils.toIso(date);
            session.pagesRead = session.endPage - session.startPage;
            session.notes = session.notes == null ? "" : session.notes.trim();
            session.createdAt = DateUtils.nowIsoDateTime();

            ReadingSessionEntity existing = session.id > 0
                    ? sessionDao.getByIdSync(session.id) : null;
            if (session.id > 0 && existing == null) {
                postError(callback, appContext.getString(R.string.reading_error_session_missing));
                return;
            }

            database.runInTransaction(() -> {
                if (existing == null) {
                    session.id = sessionDao.insert(session);
                } else {
                    session.createdAt = existing.createdAt;
                    sessionDao.update(session);
                }
                refreshBookProgress(book, session.bookId);
            });

            TaskRepository.getInstance(appContext)
                    .completeLinkedReadingTasks(session.bookId, date);
            post(() -> callback.onSuccess(session));
        });
    }

    public void deleteSession(long sessionId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingSessionEntity session = sessionDao.getByIdSync(sessionId);
            if (session == null) {
                postError(callback, appContext.getString(R.string.reading_error_session_missing));
                return;
            }
            ReadingBookEntity book = bookDao.getByIdSync(session.bookId);
            database.runInTransaction(() -> {
                sessionDao.deleteById(sessionId);
                if (book != null) {
                    refreshBookProgress(book, book.id);
                }
            });
            post(() -> callback.onSuccess(null));
        });
    }

    public void saveNote(ReadingNoteEntity note, Callback<ReadingNoteEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            ReadingBookEntity book = bookDao.getByIdSync(note.bookId);
            if (book == null) {
                postError(callback, appContext.getString(R.string.reading_error_book_missing));
                return;
            }
            String content = note.content == null ? "" : note.content.trim();
            if (content.isEmpty()) {
                postError(callback, appContext.getString(R.string.reading_error_note_empty));
                return;
            }
            if (note.pageNumber < 0) {
                postError(callback, appContext.getString(R.string.reading_error_note_page));
                return;
            }
            if (book.totalPages > 0 && note.pageNumber > book.totalPages) {
                postError(callback, appContext.getString(R.string.reading_error_note_page));
                return;
            }
            note.content = content;
            note.updatedAt = DateUtils.nowIsoDateTime();
            ReadingNoteEntity existing = note.id > 0 ? noteDao.getByIdSync(note.id) : null;
            if (note.id > 0 && existing == null) {
                postError(callback, appContext.getString(R.string.reading_error_note_missing));
                return;
            }
            if (existing == null) {
                note.createdAt = DateUtils.nowIsoDateTime();
                note.id = noteDao.insert(note);
            } else {
                note.createdAt = existing.createdAt;
                noteDao.update(note);
            }
            post(() -> callback.onSuccess(note));
        });
    }

    public void deleteNote(long noteId, Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            noteDao.deleteById(noteId);
            post(() -> callback.onSuccess(null));
        });
    }

    public void saveGoal(String period, int targetPages, int targetMinutes,
                         Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (!ReadingGoalEntity.PERIOD_DAILY.equals(period)
                    && !ReadingGoalEntity.PERIOD_WEEKLY.equals(period)
                    && !ReadingGoalEntity.PERIOD_MONTHLY.equals(period)) {
                postError(callback, appContext.getString(R.string.reading_error_goal_period));
                return;
            }
            if (targetPages < 0 || targetMinutes < 0) {
                postError(callback, appContext.getString(R.string.reading_error_goal_target));
                return;
            }
            if (targetPages == 0 && targetMinutes == 0) {
                goalDao.deleteByPeriod(period);
            } else {
                ReadingGoalEntity existing = goalDao.getByPeriodSync(period);
                ReadingGoalEntity goal = new ReadingGoalEntity();
                goal.id = existing == null ? 0 : existing.id;
                goal.period = period;
                goal.targetPages = targetPages;
                goal.targetMinutes = targetMinutes;
                goal.updatedAt = DateUtils.nowIsoDateTime();
                goalDao.upsert(goal);
            }
            post(() -> callback.onSuccess(null));
        });
    }

    /** Recomputes status and timestamp from the stored sessions of one book. */
    private void refreshBookProgress(ReadingBookEntity book, long bookId) {
        Integer maxEnd = sessionDao.maxEndPageSync(bookId);
        int current = Math.max(book.startPage, maxEnd == null ? 0 : maxEnd);
        if (book.totalPages > 0 && current >= book.totalPages) {
            book.status = ReadingBookEntity.STATUS_COMPLETED;
        } else if (ReadingBookEntity.STATUS_COMPLETED.equals(book.status)) {
            book.status = ReadingBookEntity.STATUS_READING;
        } else if (ReadingBookEntity.STATUS_PLANNED.equals(book.status)
                || ReadingBookEntity.STATUS_PAUSED.equals(book.status)) {
            book.status = ReadingBookEntity.STATUS_READING;
        }
        book.updatedAt = DateUtils.nowIsoDateTime();
        bookDao.update(book);
    }

    private static boolean isKnownStatus(String status) {
        return ReadingBookEntity.STATUS_PLANNED.equals(status)
                || ReadingBookEntity.STATUS_READING.equals(status)
                || ReadingBookEntity.STATUS_COMPLETED.equals(status)
                || ReadingBookEntity.STATUS_PAUSED.equals(status);
    }

    private void post(Runnable runnable) {
        AppExecutors.getInstance().mainThread().post(runnable);
    }

    private void postError(Callback<?> callback, String message) {
        post(() -> callback.onError(message));
    }
}

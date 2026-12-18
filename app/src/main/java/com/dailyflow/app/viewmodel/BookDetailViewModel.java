package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.dailyflow.app.data.entity.ReadingBookEntity;
import com.dailyflow.app.data.entity.ReadingNoteEntity;
import com.dailyflow.app.data.entity.ReadingSessionEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.ReadingRepository;

import java.util.List;

public class BookDetailViewModel extends AndroidViewModel {

    private final ReadingRepository repository;

    public BookDetailViewModel(@NonNull Application application) {
        super(application);
        repository = ReadingRepository.getInstance(application);
    }

    public LiveData<ReadingBookEntity> observeBook(long bookId) {
        return repository.observeBook(bookId);
    }

    public LiveData<List<ReadingSessionEntity>> observeSessions(long bookId) {
        return repository.observeSessions(bookId);
    }

    public LiveData<List<ReadingNoteEntity>> observeNotes(long bookId) {
        return repository.observeNotes(bookId);
    }

    public void deleteBook(long bookId, Callback<Void> callback) {
        repository.deleteBook(bookId, callback);
    }

    public void deleteSession(long sessionId, Callback<Void> callback) {
        repository.deleteSession(sessionId, callback);
    }

    public void deleteNote(long noteId, Callback<Void> callback) {
        repository.deleteNote(noteId, callback);
    }
}

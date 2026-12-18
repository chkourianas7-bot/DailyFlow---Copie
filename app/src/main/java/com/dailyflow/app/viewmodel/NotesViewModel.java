package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.dailyflow.app.R;
import com.dailyflow.app.data.entity.DailyNoteEntity;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.NoteRepository;

import java.time.LocalDate;

public class NotesViewModel extends AndroidViewModel {

    private final NoteRepository repository;
    private final MutableLiveData<LocalDate> selectedDate =
            new MutableLiveData<>(LocalDate.now());
    private final LiveData<DailyNoteEntity> note;
    private final MutableLiveData<String> saveState = new MutableLiveData<>();

    public NotesViewModel(@NonNull Application application) {
        super(application);
        repository = NoteRepository.getInstance(application);
        note = Transformations.switchMap(selectedDate,
                date -> repository.observeNote(date.toString()));
    }

    public LiveData<DailyNoteEntity> getNote() {
        return note;
    }

    public LiveData<LocalDate> getSelectedDate() {
        return selectedDate;
    }

    public LiveData<String> getSaveState() {
        return saveState;
    }

    public void selectDate(LocalDate date) {
        if (date != null && !date.equals(selectedDate.getValue())) {
            selectedDate.setValue(date);
        }
    }

    public void save(String content) {
        LocalDate date = selectedDate.getValue();
        if (date == null) {
            return;
        }
        saveState.setValue(getApplication().getString(R.string.saving_note));
        repository.save(date.toString(), content, new Callback<DailyNoteEntity>() {
            @Override
            public void onSuccess(DailyNoteEntity result) {
                saveState.setValue(getApplication().getString(R.string.saved));
            }

            @Override
            public void onError(String message) {
                saveState.setValue(message);
            }
        });
    }

    public void delete() {
        LocalDate date = selectedDate.getValue();
        if (date == null) {
            return;
        }
        repository.delete(date.toString(), new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                saveState.setValue(getApplication().getString(R.string.note_deleted));
            }

            @Override
            public void onError(String message) {
                saveState.setValue(message);
            }
        });
    }
}

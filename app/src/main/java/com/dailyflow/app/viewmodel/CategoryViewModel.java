package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.model.CategoryWithCount;
import com.dailyflow.app.data.repository.Callback;
import com.dailyflow.app.data.repository.CategoryRepository;

import java.util.List;

public class CategoryViewModel extends AndroidViewModel {

    private final CategoryRepository repository;

    public CategoryViewModel(@NonNull Application application) {
        super(application);
        repository = CategoryRepository.getInstance(application);
    }

    public LiveData<List<CategoryWithCount>> getCategoriesWithCounts() {
        return repository.observeWithCounts();
    }

    public LiveData<List<CategoryEntity>> getCategories() {
        return repository.observeAll();
    }

    public void save(CategoryEntity category, Callback<CategoryEntity> callback) {
        repository.save(category, callback);
    }

    public void delete(long categoryId, boolean deleteTasks, long moveToCategoryId,
                       Callback<Void> callback) {
        repository.delete(categoryId, deleteTasks, moveToCategoryId, callback);
    }
}

package com.dailyflow.app.data.repository;

import android.content.Context;
import android.os.Handler;

import androidx.lifecycle.LiveData;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.dao.CategoryDao;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.model.CategoryWithCount;
import com.dailyflow.app.utils.DateUtils;

import java.util.ArrayList;
import java.util.List;

public class CategoryRepository {

    private static volatile CategoryRepository instance;

    private final Context appContext;
    private final AppDatabase database;
    private final CategoryDao categoryDao;
    private final Handler mainThread;

    private CategoryRepository(Context context) {
        appContext = context.getApplicationContext();
        database = AppDatabase.getInstance(appContext);
        categoryDao = database.categoryDao();
        mainThread = AppExecutors.getInstance().mainThread();
    }

    public static CategoryRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (CategoryRepository.class) {
                if (instance == null) {
                    instance = new CategoryRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<List<CategoryEntity>> observeAll() {
        return categoryDao.observeAll();
    }

    public LiveData<List<CategoryWithCount>> observeWithCounts() {
        return categoryDao.observeWithCounts();
    }

    public void getCategories(Callback<List<CategoryEntity>> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<CategoryEntity> categories = categoryDao.getAllSync();
            mainThread.post(() -> callback.onSuccess(categories));
        });
    }

    /**
     * Seeds the three default categories on first launch (or after a full reset).
     */
    public void ensureDefaults() {
        AppExecutors.getInstance().diskIO().execute(() -> {
            if (categoryDao.countSync() == 0) {
                List<CategoryEntity> defaults = buildDefaults(appContext);
                database.runInTransaction(() -> {
                    for (CategoryEntity category : defaults) {
                        categoryDao.insert(category);
                    }
                });
            }
        });
    }

    public static List<CategoryEntity> buildDefaults(Context context) {
        String createdAt = DateUtils.nowIsoDateTime();
        List<CategoryEntity> defaults = new ArrayList<>(3);
        defaults.add(new CategoryEntity(context.getString(R.string.default_category_home),
                "#9671C8", "home", createdAt));
        defaults.add(new CategoryEntity(context.getString(R.string.default_category_work),
                "#6499D4", "work", createdAt));
        defaults.add(new CategoryEntity(context.getString(R.string.default_category_worship),
                "#258B55", "worship", createdAt));
        return defaults;
    }

    public void save(CategoryEntity category, Callback<CategoryEntity> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            String name = category.name == null ? "" : category.name.trim();
            if (name.isEmpty()) {
                postError(callback, appContext.getString(R.string.category_name_required));
                return;
            }
            List<CategoryEntity> existing = categoryDao.getAllSync();
            for (CategoryEntity other : existing) {
                if (other.id != category.id && other.name.equalsIgnoreCase(name)) {
                    postError(callback, appContext.getString(R.string.category_exists));
                    return;
                }
            }
            category.name = name;
            if (category.color == null || category.color.isEmpty()) {
                category.color = "#258B55";
            }
            if (category.icon == null || category.icon.isEmpty()) {
                category.icon = "category";
            }
            if (category.createdAt == null || category.createdAt.isEmpty()) {
                category.createdAt = DateUtils.nowIsoDateTime();
            }
            if (category.id == 0) {
                category.id = categoryDao.insert(category);
            } else {
                categoryDao.update(category);
            }
            mainThread.post(() -> callback.onSuccess(category));
        });
    }

    /**
     * Deletes a category, either deleting its tasks or moving them first.
     */
    public void delete(long categoryId, boolean deleteTasks, long moveToCategoryId,
                       Callback<Void> callback) {
        AppExecutors.getInstance().diskIO().execute(() -> {
            List<CategoryEntity> all = categoryDao.getAllSync();
            if (all.size() <= 1) {
                postError(callback, appContext.getString(R.string.last_category_error));
                return;
            }
            CategoryEntity target = categoryDao.getByIdSync(categoryId);
            if (target == null) {
                postError(callback, appContext.getString(R.string.error_category_not_found));
                return;
            }
            int taskCount = database.taskDao().countByCategorySync(categoryId);

            if (taskCount > 0 && !deleteTasks) {
                if (moveToCategoryId <= 0 || moveToCategoryId == categoryId) {
                    postError(callback, appContext.getString(R.string.category_has_tasks));
                    return;
                }
                if (categoryDao.getByIdSync(moveToCategoryId) == null) {
                    postError(callback, appContext.getString(R.string.error_category_not_found));
                    return;
                }
                database.runInTransaction(() -> {
                    database.taskDao().reassignCategory(categoryId, moveToCategoryId);
                    categoryDao.delete(target);
                });
            } else {
                database.runInTransaction(() -> {
                    if (deleteTasks) {
                        database.taskDao().deleteByCategory(categoryId);
                    }
                    categoryDao.delete(target);
                });
            }
            mainThread.post(() -> callback.onSuccess(null));
        });
    }

    private void postError(Callback<?> callback, String message) {
        mainThread.post(() -> callback.onError(message));
    }
}

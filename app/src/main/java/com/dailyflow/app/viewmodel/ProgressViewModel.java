package com.dailyflow.app.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.dailyflow.app.data.entity.CategoryEntity;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.model.MonthStats;
import com.dailyflow.app.data.model.StatsData;
import com.dailyflow.app.data.model.TaskWithCategory;
import com.dailyflow.app.data.repository.TaskRepository;
import com.dailyflow.app.utils.ProgressCalculator;
import com.dailyflow.app.utils.ScheduleEngine;
import com.dailyflow.app.utils.StatsEngine;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ProgressViewModel extends AndroidViewModel {

    private final MediatorLiveData<MonthStats> stats = new MediatorLiveData<>();
    private final MediatorLiveData<StatsData> overall = new MediatorLiveData<>();
    private final MutableLiveData<YearMonth> month = new MutableLiveData<>(YearMonth.now());

    private List<TaskEntity> tasks = Collections.emptyList();
    private List<CategoryEntity> categories = Collections.emptyList();
    private List<TaskCompletionEntity> completions = Collections.emptyList();

    public ProgressViewModel(@NonNull Application application) {
        super(application);
        TaskRepository repository = TaskRepository.getInstance(application);
        stats.addSource(repository.observeActiveTasks(), list -> {
            tasks = list == null ? Collections.emptyList() : list;
            recompute();
        });
        overall.addSource(repository.observeActiveTasks(), list -> {
            tasks = list == null ? Collections.emptyList() : list;
            recompute();
        });
        stats.addSource(repository.observeCompletions(), list -> {
            completions = list == null ? Collections.emptyList() : list;
            recompute();
        });
        overall.addSource(repository.observeCompletions(), list -> {
            completions = list == null ? Collections.emptyList() : list;
            recompute();
        });
        overall.addSource(repository.observeCategories(), list -> {
            categories = list == null ? Collections.emptyList() : list;
            recompute();
        });
        stats.addSource(month, value -> recompute());
    }

    public LiveData<MonthStats> getStats() {
        return stats;
    }

    public LiveData<StatsData> getOverall() {
        return overall;
    }

    public LiveData<YearMonth> getMonth() {
        return month;
    }

    public void previousMonth() {
        YearMonth current = month.getValue();
        if (current != null) {
            month.setValue(current.minusMonths(1));
        }
    }

    public void nextMonth() {
        YearMonth current = month.getValue();
        if (current != null) {
            month.setValue(current.plusMonths(1));
        }
    }

    public void goToToday() {
        month.setValue(YearMonth.now());
    }

    public void refresh() {
        recompute();
    }

    /** Rows scheduled on a given day, used by the day-detail dialog. */
    public List<TaskWithCategory> tasksForDate(LocalDate date) {
        List<TaskWithCategory> result = new ArrayList<>();
        Map<Long, CategoryEntity> categoriesById = new HashMap<>();
        for (CategoryEntity category : categories) {
            categoriesById.put(category.id, category);
        }
        Map<Long, Map<String, TaskCompletionEntity>> index =
                ProgressCalculator.indexCompletions(completions);
        for (TaskEntity task : tasks) {
            if (!ScheduleEngine.isScheduledOn(task, date)) {
                continue;
            }
            result.add(new TaskWithCategory(task, categoriesById.get(task.categoryId),
                    ProgressCalculator.statusFor(task, date, index), date, false, true));
        }
        return result;
    }

    private void recompute() {
        YearMonth current = month.getValue();
        if (current == null) {
            current = YearMonth.now();
        }
        stats.setValue(ProgressCalculator.buildMonthStats(
                tasks, completions, current, LocalDate.now()));
        overall.setValue(StatsEngine.build(tasks, categories, completions, LocalDate.now()));
    }
}

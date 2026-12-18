package com.dailyflow.app.reminders;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.utils.ProgressCalculator;

import java.time.LocalDate;

/**
 * Posts the optional daily recap and re-arms tomorrow's run.
 */
public class DailySummaryWorker extends Worker {

    public DailySummaryWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!AlarmSettings.isDailySummaryEnabled(context)) {
            return Result.success();
        }
        try {
            AppDatabase database = AppDatabase.getInstance(context);
            HomeData data = ProgressCalculator.buildHomeData(
                    database.taskDao().getActiveSync(),
                    database.categoryDao().getAllSync(),
                    database.completionDao().getAllSync(),
                    database.subtaskDao().getAllSync(),
                    LocalDate.now());
            if (data.total > 0) {
                NotificationHelper.showDailySummary(context, data.done, data.total);
            }
        } finally {
            DailySummaryScheduler.schedule(context);
        }
        return Result.success();
    }
}

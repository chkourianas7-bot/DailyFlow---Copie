package com.dailyflow.app.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.dailyflow.app.R;
import com.dailyflow.app.data.AppExecutors;
import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.model.HomeData;
import com.dailyflow.app.ui.main.MainActivity;
import com.dailyflow.app.utils.ProgressCalculator;

import java.time.LocalDate;

/**
 * Home-screen widget showing today's completion and the next open task. All data
 * comes from the Room store; the widget never invents numbers.
 */
public class TodayWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        Context appContext = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(appContext);
            HomeData data = ProgressCalculator.buildHomeData(
                    database.taskDao().getActiveSync(),
                    database.categoryDao().getAllSync(),
                    database.completionDao().getAllSync(),
                    database.subtaskDao().getAllSync(),
                    LocalDate.now());
            for (int appWidgetId : appWidgetIds) {
                manager.updateAppWidget(appWidgetId, buildViews(appContext, data));
            }
        });
    }

    /** Called after the app changes data so the widget does not lag behind. */
    public static void refresh(Context context) {
        Context appContext = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        if (manager == null) {
            return;
        }
        ComponentName component = new ComponentName(appContext, TodayWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        if (ids == null || ids.length == 0) {
            return;
        }
        new TodayWidgetProvider().onUpdate(appContext, manager, ids);
    }

    private static RemoteViews buildViews(Context context, HomeData data) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.app_widget);
        views.setTextViewText(R.id.widget_percent,
                context.getString(R.string.percent_format, data.percent));
        views.setProgressBar(R.id.widget_progress, 100, data.percent, false);
        views.setTextViewText(R.id.widget_summary, context.getString(
                R.string.widget_summary, data.done, data.total));
        if (data.nextUp == null) {
            views.setTextViewText(R.id.widget_next, context.getString(R.string.widget_all_done));
        } else {
            StringBuilder next = new StringBuilder();
            int shown = 0;
            for (com.dailyflow.app.data.model.TaskWithCategory item : data.tasks) {
                if (item.isDone()) {
                    continue;
                }
                if (shown == 3) {
                    break;
                }
                if (next.length() > 0) {
                    next.append('\n');
                }
                next.append(context.getString(R.string.widget_next_up, item.task.title));
                shown++;
            }
            views.setTextViewText(R.id.widget_next,
                    next.length() == 0 ? context.getString(R.string.widget_all_done) : next);
        }
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_percent, content);
        views.setOnClickPendingIntent(R.id.widget_summary, content);
        views.setOnClickPendingIntent(R.id.widget_next, content);
        return views;
    }
}

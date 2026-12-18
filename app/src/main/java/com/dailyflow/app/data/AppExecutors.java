package com.dailyflow.app.data;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Small application-wide executor set. Database work never runs on the main thread.
 */
public final class AppExecutors {

    private static volatile AppExecutors instance;

    private final ExecutorService diskIO;
    private final Handler mainThread;

    private AppExecutors() {
        diskIO = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "dailyflow-db");
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        mainThread = new Handler(Looper.getMainLooper());
    }

    public static AppExecutors getInstance() {
        if (instance == null) {
            synchronized (AppExecutors.class) {
                if (instance == null) {
                    instance = new AppExecutors();
                }
            }
        }
        return instance;
    }

    public ExecutorService diskIO() {
        return diskIO;
    }

    public Handler mainThread() {
        return mainThread;
    }
}

package com.dailyflow.app;

import androidx.work.testing.WorkManagerTestInitHelper;

/**
 * Test application that initializes WorkManager before the app's startup code
 * runs, mirroring what the androidx.startup provider does on a real device.
 */
public class TestDailyFlowApp extends DailyFlowApp {

    @Override
    public void onCreate() {
        WorkManagerTestInitHelper.initializeTestWorkManager(this);
        super.onCreate();
    }
}

package com.dailyflow.app.data.repository;

import android.content.Context;
import android.provider.Settings;

/** Production boot-count source. Returns 0 when the platform does not expose it. */
public final class SystemBootCountProvider implements BootCountProvider {

    private final Context appContext;

    public SystemBootCountProvider(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public int currentBootCount() {
        try {
            return Settings.Global.getInt(
                    appContext.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        } catch (Exception ignored) {
            return 0;
        }
    }
}

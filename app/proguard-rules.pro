# DailyFlow release rules.
# Room entities are read reflectively by generated code and backup codec.
-keep class com.dailyflow.app.data.entity.** { *; }

# WorkManager recreates workers by class name.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Alarm/notification components are referenced from the manifest, but the
# receivers also have to survive shrinking for explicit PendingIntents.
-keep class com.dailyflow.app.reminders.** { *; }
-keep class com.dailyflow.app.ui.alarm.** { *; }

# The home-screen widget and its provider are referenced from the manifest and
# are instantiated by the system.
-keep class com.dailyflow.app.widget.** { *; }

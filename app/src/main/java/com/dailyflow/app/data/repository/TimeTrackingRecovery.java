package com.dailyflow.app.data.repository;

import com.dailyflow.app.data.database.AppDatabase;
import com.dailyflow.app.data.entity.TaskCompletionEntity;
import com.dailyflow.app.data.entity.TaskEntity;
import com.dailyflow.app.data.entity.TaskTimeSessionEntity;
import com.dailyflow.app.utils.TaskLifecycleRules;

import java.util.List;

/**
 * Recovers timers after the process or the device restarted.
 *
 * <p>A running session is only trusted while the boot count still matches. After a
 * reboot the elapsed wall-clock time is uncertain, so the session becomes
 * {@code INTERRUPTED}: its original start is preserved, it stops owning the active
 * slot, and it contributes zero until the user reviews it. Closed history is never
 * touched. Recovery is idempotent.</p>
 */
public final class TimeTrackingRecovery {

    private final AppDatabase database;
    private final BootCountProvider bootCountProvider;

    public TimeTrackingRecovery(AppDatabase database, BootCountProvider bootCountProvider) {
        this.database = database;
        this.bootCountProvider = bootCountProvider;
    }

    /** @return how many running sessions were marked interrupted. */
    public int recover() {
        List<TaskTimeSessionEntity> running =
                database.taskTimeSessionDao().getRunningSync();
        if (running.isEmpty()) {
            return 0;
        }
        int currentBoot = bootCountProvider.currentBootCount();
        int[] changed = {0};
        database.runInTransaction(() -> {
            for (TaskTimeSessionEntity session : running) {
                if (session.activeSlot == null) {
                    continue;
                }
                boolean rebooted = currentBoot > 0 && session.bootCount != currentBoot;
                boolean terminal = isTerminalOccurrence(session);
                if (!rebooted && !terminal) {
                    continue;
                }
                if (database.taskTimeSessionDao().markInterrupted(session.id) > 0) {
                    changed[0]++;
                }
            }
        });
        return changed[0];
    }

    private boolean isTerminalOccurrence(TaskTimeSessionEntity session) {
        TaskCompletionEntity completion = database.completionDao()
                .getForDateSync(session.taskId, session.occurrenceDate);
        if (completion == null) {
            return false;
        }
        String status = completion.status;
        return TaskEntity.STATUS_DONE.equals(status)
                || TaskEntity.STATUS_CANCELLED.equals(status)
                || TaskEntity.STATUS_SKIPPED.equals(status)
                || TaskLifecycleRules.isTerminal(status);
    }
}

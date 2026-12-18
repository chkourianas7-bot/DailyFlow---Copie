package com.dailyflow.app.utils;

import android.os.SystemClock;

/**
 * Elapsed time for the single running session, anchored to a monotonic clock.
 *
 * <p>The wall clock is read only once per session, when the session is first observed after
 * the app process starts. From then on the duration advances with
 * {@link SystemClock#elapsedRealtime()}, so the user changing the device clock or timezone
 * cannot make the visible timer jump or go backwards. A different session id starts a new
 * anchor, which is what a pause/resume cycle does.</p>
 *
 * <p>Across a process restart the anchor is seeded again from the stored session start, as
 * the lifecycle design specifies. A reboot is handled earlier by boot-count recovery, which
 * marks the session interrupted before any UI reads it.</p>
 */
public final class MonotonicElapsed {

    /** Injectable clocks so the monotonic behavior can be tested without Android. */
    public interface TimeSource {
        long wallClockMillis();

        long elapsedRealtimeMillis();
    }

    private final TimeSource timeSource;
    private long sessionId = -1L;
    private long elapsedMillis;
    private long anchoredRealtimeMillis;

    public MonotonicElapsed(TimeSource timeSource) {
        this.timeSource = timeSource;
    }

    public static MonotonicElapsed system() {
        return new MonotonicElapsed(new TimeSource() {
            @Override
            public long wallClockMillis() {
                return System.currentTimeMillis();
            }

            @Override
            public long elapsedRealtimeMillis() {
                return SystemClock.elapsedRealtime();
            }
        });
    }

    /**
     * Returns the session's elapsed time. The first call for a session seeds the duration
     * from the wall clock; later calls for the same session only add monotonic time.
     */
    public long elapsedMillis(long sessionId, long startedAtEpochMillis) {
        long nowRealtime = timeSource.elapsedRealtimeMillis();
        if (sessionId != this.sessionId) {
            this.sessionId = sessionId;
            this.elapsedMillis = Math.max(0L,
                    timeSource.wallClockMillis() - startedAtEpochMillis);
            this.anchoredRealtimeMillis = nowRealtime;
            return this.elapsedMillis;
        }
        long advanced = nowRealtime - anchoredRealtimeMillis;
        if (advanced > 0L) {
            elapsedMillis += advanced;
            anchoredRealtimeMillis = nowRealtime;
        } else if (advanced < 0L) {
            // elapsedRealtime must not go backwards; drop the unexplained delta.
            anchoredRealtimeMillis = nowRealtime;
        }
        return elapsedMillis;
    }
}

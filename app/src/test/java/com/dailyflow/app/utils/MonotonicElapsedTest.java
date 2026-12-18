package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Proves the live timer's elapsed duration is anchored to a monotonic clock after the
 * first observation, so wall-clock or timezone changes cannot move it.
 */
public class MonotonicElapsedTest {

    private static final long SESSION = 7L;

    private static final class FakeTime implements MonotonicElapsed.TimeSource {
        long wall;
        long realtime;

        @Override
        public long wallClockMillis() {
            return wall;
        }

        @Override
        public long elapsedRealtimeMillis() {
            return realtime;
        }
    }

    @Test
    public void firstObservationSeedsFromWallClock() {
        FakeTime time = new FakeTime();
        time.wall = 1_000_000L;
        time.realtime = 5_000L;
        MonotonicElapsed elapsed = new MonotonicElapsed(time);

        assertEquals(20_000L, elapsed.elapsedMillis(SESSION, 980_000L));
    }

    @Test
    public void wallClockChangesAfterTheAnchorAreIgnored() {
        FakeTime time = new FakeTime();
        time.wall = 1_000_000L;
        time.realtime = 5_000L;
        MonotonicElapsed elapsed = new MonotonicElapsed(time);
        assertEquals(20_000L, elapsed.elapsedMillis(SESSION, 980_000L));

        time.wall -= 900_000L; // the user moves the clock back
        time.realtime += 2_000L;
        assertEquals(22_000L, elapsed.elapsedMillis(SESSION, 980_000L));

        time.wall += 9_000_000L; // and then forward
        time.realtime += 3_000L;
        assertEquals(25_000L, elapsed.elapsedMillis(SESSION, 980_000L));
    }

    @Test
    public void newSessionReseedsFromTheWallClock() {
        FakeTime time = new FakeTime();
        time.wall = 1_000_000L;
        time.realtime = 5_000L;
        MonotonicElapsed elapsed = new MonotonicElapsed(time);
        assertEquals(20_000L, elapsed.elapsedMillis(SESSION, 980_000L));

        time.wall += 60_000L;
        time.realtime += 30_000L;
        assertEquals(45_000L, elapsed.elapsedMillis(SESSION + 1L, 1_015_000L));
    }

    @Test
    public void backwardsWallClockAtSeedClampsToZero() {
        FakeTime time = new FakeTime();
        time.wall = 500_000L;
        time.realtime = 1_000L;
        MonotonicElapsed elapsed = new MonotonicElapsed(time);

        assertEquals(0L, elapsed.elapsedMillis(SESSION, 600_000L));
    }

    @Test
    public void backwardsRealtimeDoesNotReduceElapsed() {
        FakeTime time = new FakeTime();
        time.wall = 1_000_000L;
        time.realtime = 10_000L;
        MonotonicElapsed elapsed = new MonotonicElapsed(time);
        assertEquals(20_000L, elapsed.elapsedMillis(SESSION, 980_000L));

        time.realtime = 9_000L;
        assertEquals(20_000L, elapsed.elapsedMillis(SESSION, 980_000L));

        time.realtime = 11_000L;
        assertEquals(22_000L, elapsed.elapsedMillis(SESSION, 980_000L));
    }
}

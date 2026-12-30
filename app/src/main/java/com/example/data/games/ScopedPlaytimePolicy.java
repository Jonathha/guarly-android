package com.example.data.games;

/** Conservative, process-local accounting; never credits a sleep/reboot gap. */
public final class ScopedPlaytimePolicy {
    private ScopedPlaytimePolicy() {}
    public static final long POLL_MS = 2000L;
    public static final long MAX_GAP_MS = 6000L;

    public static boolean validInterval(long elapsed, long wall) {
        return elapsed > 0 && elapsed <= MAX_GAP_MS && wall > 0
            && wall <= MAX_GAP_MS && Math.abs(elapsed - wall) <= 500L;
    }

    /** Exit is the first observed end within the interval, or -1 if still active. */
    public static long credit(long elapsed, long wall, long exitOffset) {
        if (!validInterval(elapsed, wall)) return 0;
        return exitOffset < 0 ? elapsed : Math.max(0, Math.min(elapsed, exitOffset));
    }
}

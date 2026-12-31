package com.zayon.optimize.overlay;

/** One Android recreation can consume one visible game panel. */
final class VisualRecoveryPolicy {
    enum Decision { WAIT, ATTACH, KEEP, STOP }
    private boolean attached, stopped;
    private int stableSamples;

    static boolean matches(boolean lowMemoryExit, int savedPid, int exitedPid, long visibleAt,
                           long exitedAt, long now, long remaining) {
        return lowMemoryExit && savedPid > 0 && savedPid == exitedPid && visibleAt > 0
                && visibleAt <= exitedAt && exitedAt <= now && remaining > 0;
    }

    Decision next(boolean current, boolean gameVisible, boolean permitted, boolean authorized,
                  boolean lowMemory, long available, long threshold) {
        if (stopped || !current || !gameVisible || !permitted || !authorized) {
            stopped = true;
            return Decision.STOP;
        }
        if (attached) return Decision.KEEP;
        if (lowMemory || available <= threshold) {
            stableSamples = 0;
            return Decision.WAIT;
        }
        if (++stableSamples < 2) return Decision.WAIT;
        attached = true;
        return Decision.ATTACH;
    }
}

package com.zayon.optimize.overlay;

/** Separate one-shot, presentation-only handoff after an already confirmed game exit. */
final class PostGameVisualRecoveryPolicy {
    enum Decision { WAIT, ATTACH, KEEP, STOP }
    private boolean attached, stopped;
    private int stableSamples;

    static boolean eligible(String reason, boolean wasVisible, boolean dismissed, boolean alreadyReopened) {
        return wasVisible && !dismissed && !alreadyReopened && ("game_closed".equals(reason) || "game_crashed".equals(reason));
    }

    Decision next(boolean authorized, boolean allowedSurface, boolean lowMemory, long available, long threshold) {
        if(stopped || !authorized || (attached && !allowedSurface)) {
            stopped=true;return Decision.STOP;
        }
        if(attached)return Decision.KEEP;
        if(!allowedSurface || lowMemory || available<=threshold){stableSamples=0;return Decision.WAIT;}
        if(++stableSamples<2)return Decision.WAIT;
        attached=true;return Decision.ATTACH;
    }
}

package com.example.cloud.ui;

/** Pure product decisions from the same protected cloud generation as Game
 * Space. No session, process handle, package, shell or billing authority
 * crosses this interface. */
public interface CloudGameSpaceLaunchPolicy {
    enum Probe { RUNNING, STOPPED, UNKNOWN, PENDING_RESTART }
    enum Decision { WAIT, PLAY_ONLY, PROMPT, GRAPHICS_START }

    boolean wantsGraphics(boolean nonNeutral, boolean overlayMode,
                          boolean supportedTexture, boolean savedProfile);
    Decision afterProbe(boolean graphicsRequested, Probe probe, boolean pendingRestart);
}

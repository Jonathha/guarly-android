package com.example.cloud.features;

import com.example.cloud.ui.CloudGameSpaceLaunchPolicy;

/** Cloud-updatable decisions for the existing launch flow. Inputs describe
 * observed facts, not permissions or credentials. The host owns all effects. */
public final class RealCloudGameSpaceLaunchPolicy implements CloudGameSpaceLaunchPolicy {
    @Override public boolean wantsGraphics(boolean nonNeutral, boolean overlayMode,
                                           boolean supportedTexture, boolean savedProfile) {
        return nonNeutral || overlayMode || supportedTexture || savedProfile;
    }

    @Override public Decision afterProbe(boolean graphicsRequested, Probe probe, boolean pendingRestart) {
        if (probe == Probe.PENDING_RESTART
                || (pendingRestart && (probe == Probe.UNKNOWN || !graphicsRequested))) {
            return Decision.WAIT;
        }
        if (!graphicsRequested || probe == Probe.UNKNOWN) return Decision.PLAY_ONLY;
        if (probe == Probe.RUNNING) return Decision.PROMPT;
        return Decision.GRAPHICS_START;
    }
}

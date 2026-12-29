package com.example.ui.zayon;

import com.example.cloud.ui.CloudGameSpaceLaunchPolicy;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe;

/** Host-side admissibility and recovery only. The module can choose a useful
 * path, but cannot create graphics intent, process-state proof, a restart
 * confirmation or authorization. */
public final class GameSpaceLaunchPolicyBoundary {
    private GameSpaceLaunchPolicyBoundary() {}

    public static boolean hasGraphicsIntent(boolean nonNeutral, boolean overlayMode,
                                             boolean supportedTexture, boolean savedProfile) {
        return nonNeutral || overlayMode || supportedTexture || savedProfile;
    }

    public static boolean graphics(boolean proposed, boolean nonNeutral, boolean overlayMode,
                                   boolean supportedTexture, boolean savedProfile) {
        return proposed && hasGraphicsIntent(nonNeutral, overlayMode, supportedTexture, savedProfile);
    }

    /** Preserve existing behavior if a policy method fails. The verified
     * presentation itself must still exist; this is not a UI/KEY fallback. */
    public static Decision recovery(boolean requested, Probe probe, boolean pending) {
        if (probe == Probe.PENDING_RESTART || (pending && (probe == Probe.UNKNOWN || !requested))) {
            return Decision.WAIT;
        }
        if (!requested || probe == Probe.UNKNOWN) return Decision.PLAY_ONLY;
        return probe == Probe.RUNNING ? Decision.PROMPT : Decision.GRAPHICS_START;
    }

    public static Decision restart(Decision proposed, boolean requested, Probe probe, boolean pending) {
        Decision original = recovery(requested, probe, pending);
        if (proposed == original) return proposed;
        // A verified module may deliberately choose ordinary play, but cannot
        // skip unresolved restart work or invent a graphics/prompt proof.
        if (proposed == Decision.PLAY_ONLY && requested && !pending
                && (probe == Probe.RUNNING || probe == Probe.STOPPED)) return proposed;
        return original;
    }

    public static Probe proof(GameSpaceRestartProbe.Result state) {
        switch (state) {
            case RUNNING: return Probe.RUNNING;
            case STOPPED: return Probe.STOPPED;
            case PENDING_RESTART: return Probe.PENDING_RESTART;
            default: return Probe.UNKNOWN;
        }
    }
}

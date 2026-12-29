package com.example.cloud.features;

import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe;
import com.example.ui.zayon.GameSpaceLaunchPolicyBoundary;
import org.junit.Test;
import static org.junit.Assert.*;

public class RealCloudGameSpaceLaunchPolicyTest {
    @Test public void baselinePreservesAllExistingPreflightDecisions() {
        RealCloudGameSpaceLaunchPolicy policy = new RealCloudGameSpaceLaunchPolicy();
        for (int mask = 0; mask < 16; mask++) {
            boolean profile = (mask & 1) != 0;
            boolean overlay = (mask & 2) != 0;
            boolean texture = (mask & 4) != 0;
            boolean saved = (mask & 8) != 0;
            boolean proposed = policy.wantsGraphics(profile, overlay, texture, saved);
            assertEquals(mask != 0, proposed);
            assertEquals(mask != 0, GameSpaceLaunchPolicyBoundary.graphics(proposed, profile, overlay, texture, saved));
            assertFalse(GameSpaceLaunchPolicyBoundary.graphics(false, profile, overlay, texture, saved));
        }
        assertFalse(GameSpaceLaunchPolicyBoundary.graphics(true, false, false, false, false));
    }

    @Test public void sameDecisionsAsExistingRestartFlowForEveryObservedState() {
        RealCloudGameSpaceLaunchPolicy policy = new RealCloudGameSpaceLaunchPolicy();
        for (boolean graphics : new boolean[]{false,true}) {
            for (boolean pending : new boolean[]{false,true}) {
                for (Probe probe : Probe.values()) {
                    Decision old;
                    if (probe == Probe.PENDING_RESTART || (probe == Probe.UNKNOWN && pending))
                        old = Decision.WAIT;
                    else if (!graphics) old = pending ? Decision.WAIT : Decision.PLAY_ONLY;
                    else if (probe == Probe.UNKNOWN) old = Decision.PLAY_ONLY;
                    else old = probe == Probe.RUNNING ? Decision.PROMPT : Decision.GRAPHICS_START;
                    assertSame(old, policy.afterProbe(graphics, probe, pending));
                    assertSame(old, GameSpaceLaunchPolicyBoundary.recovery(graphics, probe, pending));
                    assertSame(old, GameSpaceLaunchPolicyBoundary.restart(null, graphics, probe, pending));
                    for (Decision candidate : Decision.values()) {
                        boolean ordinary = candidate == Decision.PLAY_ONLY && graphics && !pending &&
                                (probe == Probe.RUNNING || probe == Probe.STOPPED);
                        Decision expected = ordinary ? Decision.PLAY_ONLY : old;
                        assertSame(expected, GameSpaceLaunchPolicyBoundary.restart(candidate, graphics, probe, pending));
                    }
                }
            }
        }
    }
}

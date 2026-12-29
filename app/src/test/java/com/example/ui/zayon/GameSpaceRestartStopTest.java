package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameSpaceRestartStopTest {
    private static final String TOKEN = "0123456789abcdef0123456789abcdef";

    @Test public void creationOnlyArmsUniquePermissionWithoutStoppingAnything() {
        String prepare = GameSpaceRestartStop.prepare(TOKEN);
        assertTrue(prepare.contains(TOKEN + ".allow"));
        assertTrue(prepare.contains("boot_count"));
        assertFalse(prepare.contains("force-stop"));
        assertFalse(prepare.contains(".executing"));
    }

    @Test public void exactlyOneUserScopedStopAndCleanupAfterAtomicClaim() {
        String dispatch = GameSpaceRestartStop.dispatch(TOKEN, "test.game", 110123, "echo cleanup");
        int claim = dispatch.indexOf("mv /data/local/tmp/guarly-restart-" + TOKEN + ".allow");
        int cleanup = dispatch.indexOf("echo cleanup");
        int stop = dispatch.indexOf("am force-stop --user 1 test.game");
        int done = dispatch.indexOf(TOKEN + ".done.tmp");
        assertTrue(claim >= 0 && claim < cleanup && cleanup < stop && stop < done);
        assertEquals(stop, dispatch.lastIndexOf("am force-stop"));
        assertFalse(dispatch.contains(": > " + "/data/local/tmp/guarly-restart-" + TOKEN + ".allow"));
        assertTrue(dispatch.contains("__GUARLY_RESTART_DONE_" + TOKEN + "__:"));
    }

    @Test public void recoveryCancelsOnlyUnclaimedMarkerOrUsesPositiveCompletionOrReboot() {
        String recovery = GameSpaceRestartStop.reconcileCommand(TOKEN, "42");
        assertTrue(recovery.contains(TOKEN + ".done"));
        assertTrue(recovery.contains(TOKEN + ".allow"));
        assertTrue(recovery.contains(TOKEN + ".cancelled"));
        assertTrue(recovery.contains("REBOOT"));
        assertTrue(recovery.endsWith("echo WAIT"));
        assertFalse(recovery.contains("force-stop"));
        assertFalse(GameSpaceRestartStop.reconcileCommand(TOKEN, "unknown").contains("echo REBOOT"));
    }

    @Test public void delayedTimeoutCancellationCannotTargetNewerToken() {
        String newer = "abcdef0123456789abcdef0123456789";
        assertFalse(GameSpaceRestartStop.matchesToken("DISPATCH:" + newer + ":42", TOKEN));
        assertTrue(GameSpaceRestartStop.matchesToken("DISPATCH:" + TOKEN + ":42", TOKEN));
        assertFalse(GameSpaceRestartStop.matchesToken(null, TOKEN));
        assertTrue(GameSpaceRestartStop.matchesToken("PREPARE:" + newer, null));
    }

    @Test(expected = IllegalArgumentException.class)
    public void malformedTargetNeverReachesShell() {
        GameSpaceRestartStop.dispatch(TOKEN, "test.game; injected", 10123, "echo cleanup");
    }

    @Test(expected = IllegalArgumentException.class)
    public void malformedTokenNeverConstructsMarkerPath() {
        GameSpaceRestartStop.prepare("../../unexpected");
    }
}

package com.example.ui.zayon.touch;

import org.junit.Test;

import static org.junit.Assert.*;

public class ManualTouchGateTimingTest {
    @Test public void proofFromObservationStartExpiresAtExistingBoundary() {
        assertTrue(ManualTouchGate.freshAge(1000, 1000));
        assertTrue(ManualTouchGate.freshAge(1000, 1750));
        assertFalse(ManualTouchGate.freshAge(1000, 1751));
        assertFalse(ManualTouchGate.freshAge(1000, 999));
        assertFalse(ManualTouchGate.freshAge(-1, 0));
    }

    @Test public void ordinaryPollLatencyDoesNotCreateAProofGap() {
        long firstStarted = 1000;
        long firstFinished = firstStarted + 250;
        long nextStarted = firstFinished + ManualTouchGate.nextPollDelay(firstStarted, firstFinished);
        long nextFinished = nextStarted + 250;
        assertEquals(1300, nextStarted);
        assertTrue(ManualTouchGate.freshAge(firstStarted, nextFinished));
        // The old fixed-delay cadence waited a full 300 ms after completion.
        assertFalse(ManualTouchGate.freshAge(firstStarted, firstFinished + 300 + 250));
    }

    @Test public void delayedPollHasNoAccumulatingScheduleDebt() {
        assertEquals(0, ManualTouchGate.nextPollDelay(1000, 1900));
        assertFalse(ManualTouchGate.freshAge(1000, 1900));
        // Next cadence is calculated from the actual start, not the old deadline.
        assertEquals(280, ManualTouchGate.nextPollDelay(1900, 1920));
    }

    @Test public void focusProofRequiresOneUnambiguousTargetDisplay() {
        String target = "Display: mDisplayId=0\nmCurrentFocus=Window{abc u0 game.test/Activity}";
        assertTrue(ForegroundTouchProof.isFocused(target, "game.test", 0));
        assertFalse(ForegroundTouchProof.isFocused(target.replace("game.test","com.android.systemui"), "game.test", 0));
        assertFalse(ForegroundTouchProof.isFocused(target.replace("mDisplayId=0","mDisplayId=1"), "game.test", 0));
        assertFalse(ForegroundTouchProof.isFocused(target + "\nmCurrentFocus=null", "game.test", 0));
        assertFalse(ForegroundTouchProof.isFocused(target + "\nDisplay: mDisplayId=1\nmCurrentFocus=Window{other u0 other.app/Activity}", "game.test", 0));
        assertTrue(ForegroundTouchProof.isFocused(target + "\nDisplay: mDisplayId=1\nmCurrentFocus=null", "game.test", 0));
    }
}

package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundExitCheckTest {
    @Test public void previousProcessDiesButReplacementIsRunning() {
        ForegroundExitCheck state = new ForegroundExitCheck();
        long token = state.begin();
        assertTrue(token > 0);
        assertEquals(0L, state.begin()); // duplicate log line while checking
        assertEquals(ForegroundExitCheck.Decision.KEEP,
                state.decide(token, ForegroundExitCheck.Proof.RUNNING, false));
        assertFalse(state.current(token));
    }

    @Test public void onlyConfirmedTerminalProcessCanClose() {
        ForegroundExitCheck state = new ForegroundExitCheck();
        long token = state.begin();
        assertEquals(ForegroundExitCheck.Decision.RETRY,
                state.decide(token, ForegroundExitCheck.Proof.UNKNOWN, false));
        assertEquals(ForegroundExitCheck.Decision.STOP,
                state.decide(token, ForegroundExitCheck.Proof.STOPPED, true));
        assertTrue(state.current(token));
    }

    @Test public void ambiguousProbeRemainsSubjectToUsualForegroundHandling() {
        ForegroundExitCheck state = new ForegroundExitCheck();
        long token = state.begin();
        assertEquals(ForegroundExitCheck.Decision.RETRY,
                state.decide(token, ForegroundExitCheck.Proof.UNKNOWN, false));
        assertEquals(ForegroundExitCheck.Decision.KEEP_UNKNOWN,
                state.decide(token, ForegroundExitCheck.Proof.UNKNOWN, true));
        assertFalse(state.current(token));
    }

    @Test public void resumedOrReplacedWatcherCancelsStaleDeathResponse() {
        ForegroundExitCheck state = new ForegroundExitCheck();
        long old = state.begin();
        state.invalidate();
        long current = state.begin();
        assertNotEquals(old, current);
        assertEquals(ForegroundExitCheck.Decision.IGNORE,
                state.decide(old, ForegroundExitCheck.Proof.STOPPED, false));
        assertTrue(state.current(current));
        assertEquals(ForegroundExitCheck.Decision.STOP,
                state.decide(current, ForegroundExitCheck.Proof.STOPPED, false));
    }
}

package com.example.ui.zayon.gamespace;

import org.junit.Test;
import static org.junit.Assert.*;

public final class GameSpaceNoticeStateTest {
    @Test public void progressIsOnePersistentNoticeAcrossStages() {
        GameSpaceNoticeState state = new GameSpaceNoticeState();
        long first = state.progress();
        assertNotEquals(0L, first);
        assertEquals("Confirmando...", GameSpaceNoticeState.PROGRESS_TEXT);
        assertEquals(0L, state.progress());
        assertEquals(0L, state.expire(first));
        assertEquals(0L, state.general());
        assertTrue(state.isProgress());
        long cleared = state.clearProgress();
        assertNotEquals(0L, cleared);
        assertFalse(state.isProgress());
        assertFalse(state.current(first));
    }

    @Test public void terminalIssueNotHiddenByFinallyOrOldTimer() {
        GameSpaceNoticeState state = new GameSpaceNoticeState();
        long old = state.general();
        state.progress();
        long issue = state.issue();
        assertEquals(0L, state.clearProgress());
        assertEquals(0L, state.expire(old));
        assertEquals(0L, state.general());
        assertTrue(state.current(issue));
        assertNotEquals(0L, state.expire(issue));
        assertFalse(state.current(issue));
    }

    @Test public void newAttemptInvalidatesOldFadeAndModalClearsProgress() {
        GameSpaceNoticeState state = new GameSpaceNoticeState();
        long first = state.progress();
        long hide = state.clearAll();
        assertFalse(state.current(first));
        long next = state.progress();
        assertNotEquals(0L, next);
        assertFalse(state.current(hide));
        assertEquals(0L, state.expire(hide));
        assertTrue(state.current(next));
        assertTrue(state.isProgress());
    }
}

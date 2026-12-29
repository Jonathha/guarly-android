package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ResolutionUiStateTest {
    @Test public void cannotKeepBeforeVerifiedApplyAndEightSecondsBeginOnCallback() {
        ResolutionUiState state = new ResolutionUiState();
        Object view = new Object();
        long token = state.beginPreview(view);
        assertNotEquals(0L, token);
        assertEquals(0L, state.beginKeep(view, 1L));
        assertEquals(0, state.secondsLeft(1L));
        assertTrue(state.activatePreview(token, 10000L));
        assertEquals(8, state.secondsLeft(10000L));
        assertEquals(7, state.secondsLeft(11000L));
        assertEquals(1, state.secondsLeft(17999L));
        assertEquals(0, state.secondsLeft(18000L));
        assertFalse(state.canKeep(view, 18000L));
        assertEquals(0L, state.beginKeep(view, 18000L));
        assertEquals(token, state.beginRevert(view));
    }

    @Test public void oldCallbackCannotActivateReopenedView() {
        ResolutionUiState state = new ResolutionUiState();
        Object oldView = new Object(), newView = new Object();
        long old = state.beginPreview(oldView);
        assertEquals(old, state.beginRevert(oldView));
        assertFalse(state.activatePreview(old, 100L));
        assertEquals(0L, state.beginPreview(newView));
        assertTrue(state.finish(old, ResolutionUiState.Phase.REVERTING));
        long next = state.beginPreview(newView);
        assertNotEquals(old, next);
        assertFalse(state.activatePreview(old, 200L));
        assertFalse(state.finish(old, ResolutionUiState.Phase.APPLYING));
        assertTrue(state.activatePreview(next, 200L));
        assertFalse(state.canKeep(oldView, 201L));
        assertTrue(state.canKeep(newView, 201L));
    }

    @Test public void keepAndRevertAreExclusiveAndResetSerialized() {
        ResolutionUiState state = new ResolutionUiState();
        Object view = new Object();
        long token = state.beginPreview(view);
        assertEquals(0L, state.beginReset(view));
        assertTrue(state.activatePreview(token, 1000L));
        assertEquals(token, state.beginKeep(view, 1001L));
        assertEquals(0L, state.beginKeep(view, 1001L));
        assertEquals(0L, state.beginRevert(view));
        assertEquals(0L, state.beginReset(view));
        assertFalse(state.finish(token, ResolutionUiState.Phase.PREVIEW));
        assertTrue(state.finish(token, ResolutionUiState.Phase.KEEPING));
        long reset = state.beginReset(view);
        assertNotEquals(0L, reset);
        assertEquals(0L, state.beginPreview(view));
        assertTrue(state.finish(reset, ResolutionUiState.Phase.RESETTING));
    }

    @Test public void delayedTimerUsesDeadlineNotNumberOfCallbacks() {
        ResolutionUiState state = new ResolutionUiState();
        Object view = new Object();
        long token = state.beginPreview(view);
        assertTrue(state.activatePreview(token, 0L));
        assertEquals(6, state.secondsLeft(2100L));
        assertEquals(900L, state.nextTickDelay(2100L));
        assertEquals(0, state.secondsLeft(9000L));
        assertEquals(0L, state.nextTickDelay(9000L));
    }

    @Test public void hostOwnerUniqueAcrossControllersAndFailureRetainsRollbackOwnership() {
        ResolutionUiState first = new ResolutionUiState(), second = new ResolutionUiState();
        Object view = new Object();
        long oldToken = first.beginPreview(view), otherToken = second.beginPreview(view);
        String oldOwner = first.previewOwner(oldToken);
        assertNotNull(oldOwner);
        assertNotEquals(oldOwner, second.previewOwner(otherToken));
        assertTrue(first.activatePreview(oldToken, 0L));
        assertEquals(oldToken, first.beginKeep(view, 1L));
        assertTrue(first.revertAfterKeepFailure(oldToken));
        assertEquals(oldOwner, first.previewOwner(oldToken));
        assertFalse(first.activatePreview(oldToken, 1L));
        assertTrue(first.finish(oldToken, ResolutionUiState.Phase.REVERTING));
        assertNull(first.previewOwner(oldToken));
        long next = first.beginPreview(view);
        assertNotEquals(oldOwner, first.previewOwner(next));
        assertNull(first.previewOwner(oldToken));
    }

    @Test public void alreadyAppliedRequiresObservedNaturalDimensionsAndDensity() {
        assertTrue(ResolutionUiState.matchesNaturalMetrics(720,1280,320,720,1280,320,0));
        assertTrue(ResolutionUiState.matchesNaturalMetrics(720,1280,320,1280,720,320,1));
        assertTrue(ResolutionUiState.matchesNaturalMetrics(720,1280,320,720,1280,320,2));
        assertTrue(ResolutionUiState.matchesNaturalMetrics(720,1280,320,1280,720,320,3));
        assertFalse(ResolutionUiState.matchesNaturalMetrics(720,1280,320,1280,720,320,0));
        assertFalse(ResolutionUiState.matchesNaturalMetrics(720,1280,320,1280,720,300,1));
        assertFalse(ResolutionUiState.matchesNaturalMetrics(720,1280,320,1080,2400,320,0));
        assertFalse(ResolutionUiState.matchesNaturalMetrics(720,1280,320,720,1280,0,0));
        assertFalse(ResolutionUiState.matchesNaturalMetrics(720,1280,320,720,1280,320,-1));
    }

    @Test public void preservesExistingRatioAndPreviewBoundsWithFractionalDimensions() {
        assertEquals(2.9f, ResolutionUiState.ratio(1392, 480), 0.0001f);
        assertEquals(2.8f, ResolutionUiState.ratio(1344, 480), 0.0001f);
        assertEquals(1.7777778f, ResolutionUiState.ratio(720, 1280), 0.0001f);
        assertEquals(20, ResolutionUiState.previewDimension(720, 1280));
        assertEquals(36, ResolutionUiState.previewDimension(1280, 720));
        assertEquals(10, ResolutionUiState.previewDimension(0, 0));
        assertEquals(36, ResolutionUiState.previewDimension(600, 600));
    }
}

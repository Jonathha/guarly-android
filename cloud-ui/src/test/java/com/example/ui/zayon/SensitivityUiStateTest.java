package com.example.ui.zayon;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class SensitivityUiStateTest {
    @Test public void existingNavigationRemainsAvailableWhenShellIsLost() {
        for (int action : new int[]{1, 14, 15}) assertTrue(SensitivityUiState.allowed(false, action));
        for (int action : new int[]{2,3,4,5,6,7,8,9,10,11,12,13}) {
            assertFalse(SensitivityUiState.allowed(false, action));
            assertTrue(SensitivityUiState.allowed(true, action));
        }
    }

    @Test public void terminalNoticeOnlyAllowsNavigationAndSkipsTapQueries() {
        for (int i=0;i<1000;i++) assertFalse(SensitivityUiState.requestAccessSnapshot(true,false,false));
        assertTrue(SensitivityUiState.requestAccessSnapshot(true,true,false)); // reopen
        assertTrue(SensitivityUiState.requestAccessSnapshot(true,false,true)); // real privilege event
        assertTrue(SensitivityUiState.requestAccessSnapshot(false,false,false)); // temporary access check
        assertFalse(SensitivityUiState.warningOpensActivation(true));
        assertTrue(SensitivityUiState.warningOpensActivation(false));
        for (int action : new int[]{1,14,15}) assertTrue(SensitivityUiState.allowed(false,action));
        for (int action=2;action<=13;action++) assertFalse(SensitivityUiState.allowed(false,action));
    }

    @Test public void bothAxisSlidersHaveSameBoundedAndRoundedRange() {
        assertEquals(1f,SensitivityUiState.slider(-4f,248f,3f),0f);
        assertEquals(1f,SensitivityUiState.slider(0f,248f,3f),0f);
        assertEquals(3f,SensitivityUiState.slider(124f,248f,1f),0f);
        assertEquals(5f,SensitivityUiState.slider(248f,248f,1f),0f);
        assertEquals(5f,SensitivityUiState.slider(300f,248f,2f),0f);
        assertEquals(2.35f,SensitivityUiState.clamp(2.3456f,1f),0f);
    }

    @Test public void zeroWidthAndNonfiniteGestureDoNotChangeSlider() {
        assertEquals(2.4f,SensitivityUiState.slider(30f,0f,2.4f),0f);
        assertEquals(3.2f,SensitivityUiState.slider(Float.NaN,248f,3.2f),0f);
        assertEquals(1.9f,SensitivityUiState.clamp(Float.POSITIVE_INFINITY,1.9f),0f);
    }

    @Test public void zoneTabsMatchTheirDrawnWidthNotBlankGaps() {
        assertEquals(0,SensitivityUiState.zoneAt(0f,4));
        assertEquals(0,SensitivityUiState.zoneAt(59.5f,4));
        assertEquals(-1,SensitivityUiState.zoneAt(62f,4));
        assertEquals(1,SensitivityUiState.zoneAt(65.5f,4));
        assertEquals(-1,SensitivityUiState.zoneAt(128f,4));
        assertEquals(2,SensitivityUiState.zoneAt(131f,4));
        assertEquals(-1,SensitivityUiState.zoneAt(194f,4));
        assertEquals(3,SensitivityUiState.zoneAt(196.5f,4));
        assertEquals(3,SensitivityUiState.zoneAt(256f,4));
        assertEquals(-1,SensitivityUiState.zoneAt(256.1f,4));
    }

    @Test public void saveFeedbackOnlyAfterPreferenceWriteReturns() {
        AtomicInteger writes=new AtomicInteger(), failures=new AtomicInteger();
        assertTrue(SensitivityUiState.persist(writes::incrementAndGet, error -> fail("unexpected")));
        assertEquals(1,writes.get());
        IllegalStateException io=new IllegalStateException("storage");
        assertFalse(SensitivityUiState.persist(() -> { throw io; }, error -> {
            assertSame(io,error); failures.incrementAndGet();
        }));
        assertFalse(SensitivityUiState.persist(() -> { throw new NoClassDefFoundError(); }, error -> failures.incrementAndGet()));
        assertEquals(2, failures.get());
    }

    @Test public void staleSaveCallbackCannotCloseReplacementOrReopenedDraft() {
        Object panel=new Object(), editor=new Object();
        assertTrue(SensitivityUiState.ownsSaveClose(panel,panel,editor,editor,2,true,false));
        assertFalse(SensitivityUiState.ownsSaveClose(new Object(),panel,editor,editor,2,true,false));
        assertFalse(SensitivityUiState.ownsSaveClose(panel,panel,new Object(),editor,2,true,false));
        assertFalse(SensitivityUiState.ownsSaveClose(panel,panel,editor,editor,3,true,false));
        assertFalse(SensitivityUiState.ownsSaveClose(panel,panel,editor,editor,2,false,false));
        assertFalse(SensitivityUiState.ownsSaveClose(panel,panel,editor,editor,2,true,true));
    }
    @Test public void asyncAccessQueriesCoalesceAndDiscardChangedSignalResult() {
        SensitivityUiState.AccessRefresh state=new SensitivityUiState.AccessRefresh();
        long first=state.begin(0L,true,false);
        assertTrue(first>0L);
        for(int i=0;i<100;i++) assertEquals(0L,state.begin(i,false,false));
        assertEquals(0L,state.begin(100L,true,true));
        assertTrue(state.finish(first,101L));
        assertTrue(state.consumeDirty());
        long fresh=state.begin(102L,true,false);
        assertTrue(fresh>first);
        assertFalse(state.finish(first,103L));
        assertTrue(state.finish(fresh,104L));
        assertFalse(state.consumeDirty());
        assertEquals(0L,state.begin(200L,false,false));
        assertTrue(state.begin(604L,false,false)>fresh);
    }

    @Test public void detachedOrRejectedAccessQueryCannotPoisonLaterOwner() {
        SensitivityUiState.AccessRefresh state=new SensitivityUiState.AccessRefresh();
        long detached=state.begin(10L,true,false);
        state.detach();
        long replacement=state.begin(11L,true,false);
        assertFalse(state.finish(detached,12L));
        state.rejected(replacement);
        assertFalse(state.finish(replacement,13L));
        long retry=state.begin(14L,false,false);
        assertTrue(retry>replacement);
        assertTrue(state.finish(retry,15L));
    }

    @Test public void coldAccessAndQueryFailureAreNeitherDeniedNorUnsupported() {
        SensitivityUiState.AccessRefresh state = new SensitivityUiState.AccessRefresh();
        assertEquals(SensitivityUiState.Access.UNKNOWN,state.access());
        assertFalse(state.controlsAvailable(false));
        assertFalse(state.terminalNotice(true));
        assertFalse(state.warningActionAvailable(false));
        state.publish(null);
        assertEquals(SensitivityUiState.Access.QUERY_FAILED,state.access());
        assertFalse(state.warningActionAvailable(true));
        assertFalse(state.controlsAvailable(false));
        state.publish(false);
        assertEquals(SensitivityUiState.Access.DENIED,state.access());
        assertTrue(state.warningActionAvailable(false));
        assertFalse(state.terminalNotice(true));
        state.publish(true);
        assertTrue(state.controlsAvailable(false));
        assertFalse(state.controlsAvailable(true));
        assertTrue(state.terminalNotice(true));
    }

    @Test public void reopenAndPrivilegeChangesNeverReusePreviousAccess() {
        SensitivityUiState.AccessRefresh state = new SensitivityUiState.AccessRefresh();
        state.publish(true);
        long query=state.begin(1L,true,false);
        state.invalidateAccess();
        assertFalse(state.controlsAvailable(false));
        assertTrue(state.finish(query,2L));
        assertTrue(state.consumeDirty());
        long fresh=state.begin(3L,true,false);
        assertTrue(state.finish(fresh,4L));
        state.publish(true);
        assertTrue(state.controlsAvailable(false));
        state.detach();
        assertEquals(SensitivityUiState.Access.UNKNOWN,state.access());
        assertFalse(state.controlsAvailable(false));
    }

    @Test public void rejectedQueryRetriesAreBoundedAndResetOnActualResult() {
        SensitivityUiState.AccessRefresh state = new SensitivityUiState.AccessRefresh();
        assertEquals(200L,state.retryDelay());
        assertEquals(400L,state.retryDelay());
        assertEquals(800L,state.retryDelay());
        assertEquals(-1L,state.retryDelay());
        state.publish(false);
        assertEquals(200L,state.retryDelay());
        state.invalidateAccess();
        assertEquals(200L,state.retryDelay());
    }
}

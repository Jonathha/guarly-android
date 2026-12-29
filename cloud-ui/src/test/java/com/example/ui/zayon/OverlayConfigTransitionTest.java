package com.example.ui.zayon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayConfigTransitionTest {
    @Test public void successAttachesBeforeCollapsingOldPanel() {
        Object old = new Object(), replacement = new Object();
        AtomicReference<Object> active = new AtomicReference<>(old);
        List<String> events = new ArrayList<>();
        assertTrue(OverlayConfigTransition.open(() -> {
            assertSame(old, active.get());
            events.add("create"); return replacement;
        }, window -> {
            assertSame(old, active.get());
            assertSame(replacement, window);
            events.add("attach");
        }, window -> {
            assertSame(old, active.get());
            active.set(window);
            events.add("commit");
        }, error -> fail("unexpected: "+error)));
        assertSame(replacement, active.get());
        assertEquals(Arrays.asList("create","attach","commit"), events);
    }

    @Test public void constructorFailureKeepsPanelAndDoesNotAttach() {
        Object old = new Object();
        AtomicReference<Object> active = new AtomicReference<>(old);
        RuntimeException failure = new IllegalStateException("constructor");
        assertFalse(OverlayConfigTransition.open(() -> { throw failure; },
                window -> fail("attach must not run"),
                active::set, error -> assertSame(failure,error)));
        assertSame(old,active.get());
    }

    @Test public void windowAttachFailureKeepsPanelAndPermitsRetry() {
        Object old = new Object(), replacement = new Object();
        AtomicReference<Object> active = new AtomicReference<>(old);
        RuntimeException failure = new IllegalStateException("addView");
        assertFalse(OverlayConfigTransition.open(() -> replacement,
                window -> { throw failure; }, active::set,
                error -> assertSame(failure,error)));
        assertSame(old,active.get());
        assertTrue(OverlayConfigTransition.open(() -> replacement,
                window -> {},active::set,error -> fail("unexpected")));
        assertSame(replacement,active.get());
    }

    @Test public void moduleLinkageFailureKeepsPanel() {
        Object old = new Object();
        AtomicReference<Object> active = new AtomicReference<>(old);
        LinkageError failure = new NoClassDefFoundError("config");
        assertFalse(OverlayConfigTransition.open(() -> { throw failure; },
                window -> fail("attach"),active::set,error -> assertSame(failure,error)));
        assertSame(old,active.get());
    }

    @Test public void delayedAnimationCannotCloseReplacementOrStoppedPanel() {
        Object old = new Object(), replacement = new Object();
        assertTrue(OverlayConfigTransition.owns(old,old,false));
        assertFalse(OverlayConfigTransition.owns(replacement,old,false));
        assertFalse(OverlayConfigTransition.owns(null,old,false));
        assertFalse(OverlayConfigTransition.owns(old,old,true));
        assertFalse(OverlayConfigTransition.owns(null,null,false));
    }

    @Test public void fallbackWaitsForExistingHiddenIntervalRatherThanActivityDestroy() {
        long hiddenAt = 10_000L;
        assertFalse(OverlayConfigTransition.hiddenTooLong(false,hiddenAt+1,hiddenAt));
        assertFalse(OverlayConfigTransition.hiddenTooLong(false,hiddenAt+480000L,hiddenAt));
        assertTrue(OverlayConfigTransition.hiddenTooLong(false,hiddenAt+480001L,hiddenAt));
        assertFalse(OverlayConfigTransition.hiddenTooLong(true,hiddenAt+480001L,hiddenAt));
        assertFalse(OverlayConfigTransition.hiddenTooLong(false,hiddenAt+480001L,0));
    }
}

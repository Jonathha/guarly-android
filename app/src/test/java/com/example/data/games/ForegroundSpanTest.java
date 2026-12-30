package com.example.data.games;
import org.junit.Test;
import static org.junit.Assert.*;

public class ForegroundSpanTest {
    @Test public void activityTransitionDoesNotTerminateApplicationSession() {
        ForegroundSpan s = new ForegroundSpan();
        s.targetResumed("Splash");
        s.targetResumed("Main");
        s.targetPaused("Splash");
        assertTrue(s.active());
        s.targetPaused("Main");
        assertFalse(s.active());
        s.targetResumed("Main");
        assertTrue(s.active());
    }
    @Test public void departureCannotBeResurrectedWithoutNewLaunch() {
        ForegroundSpan s = new ForegroundSpan();
        s.otherResumed();
        assertFalse(s.seen());
        s.targetResumed("Main");
        s.otherResumed();
        s.targetResumed("Main");
        assertTrue(s.left());
        assertFalse(s.active());
    }
}

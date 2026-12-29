package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public final class TouchSensitivityStateTest {
    @Test public void neutralSelectedZoneDoesNotRequestManualEngine() {
        TouchSensitivityState state = new TouchSensitivityState();
        state.a = true;
        state.c = 2;
        state.d[2] = 1f;
        state.e[2] = 1f;
        state.d[0] = 3f;
        state.e[0] = 2f;
        state.b = true;
        assertFalse(state.requestsManualEffect());
        assertTrue(state.a); // The saved preference is not overwritten.
        state.c = 0;
        assertTrue(state.requestsManualEffect());
    }

    @Test public void nonNeutralEitherAxisStillRequestsManualEngine() {
        TouchSensitivityState state = new TouchSensitivityState();
        state.a = true;
        state.c = 1;
        state.d[1] = 1f;
        state.e[1] = 1.4f;
        assertTrue(state.requestsManualEffect());
        state.d[1] = 2f;
        state.e[1] = 1f;
        assertTrue(state.requestsManualEffect());
        state.a = false;
        assertFalse(state.requestsManualEffect());
    }

    @Test public void invalidRequestNotTreatedAsNeutral() {
        TouchSensitivityState state = new TouchSensitivityState();
        state.a = true;
        state.c = -1;
        assertTrue(state.requestsManualEffect());
        state.c = 4;
        assertTrue(state.requestsManualEffect());
        state.c = 1;
        state.d[1] = Float.NaN;
        state.e[1] = 1f;
        assertTrue(state.requestsManualEffect());
    }
}

package com.zayon.optimize.overlay;

import android.app.Application;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 24, application = Application.class)
public class OverlayWindowTrackerTest {
    private static final class FailingWindows implements WindowManager {
        final Set<View> live = Collections.newSetFromMap(new IdentityHashMap<>());
        boolean failImmediate, failDeferred, failAddAfterInstall;
        int immediateRemovals, deferredRemovals;

        @Override public Display getDefaultDisplay() { return null; }
        @Override public void addView(View view, ViewGroup.LayoutParams params) {
            live.add(view);
            view.setLayoutParams(params);
            if (failAddAfterInstall) throw new IllegalStateException("injected partial add");
        }
        @Override public void updateViewLayout(View view, ViewGroup.LayoutParams params) { view.setLayoutParams(params); }
        @Override public void removeView(View view) {
            deferredRemovals++;
            if (failDeferred) throw new IllegalStateException("injected deferred remove");
            live.remove(view);
        }
        @Override public void removeViewImmediate(View view) {
            immediateRemovals++;
            if (failImmediate) throw new IllegalStateException("injected immediate remove");
            live.remove(view);
        }
    }

    private static View view() { return new View(RuntimeEnvironment.getApplication()); }
    private static WindowManager.LayoutParams params() {
        return new WindowManager.LayoutParams(-1, -1, 2038, 0, -3);
    }

    @Test public void retiresEveryWindowAndRejectsOnlyStaleSessionAdd() {
        FailingWindows actual = new FailingWindows();
        OverlayWindowTracker tracker = new OverlayWindowTracker(actual);
        View dismissed = view(), one = view(), two = view();
        tracker.addView(dismissed, params());
        tracker.addView(one, params());
        tracker.addView(two, params());
        tracker.removeViewImmediate(dismissed);
        assertTrue(tracker.closeAll());
        assertTrue(actual.live.isEmpty());
        assertEquals(3, actual.immediateRemovals);
        assertThrows(IllegalStateException.class, () -> tracker.addView(view(), params()));
    }

    @Test public void immediateFailureHidesAndDisablesTouchBeforeDeferredRemoval() {
        FailingWindows actual = new FailingWindows();
        OverlayWindowTracker tracker = new OverlayWindowTracker(actual);
        View panel = view();
        tracker.addView(panel, params());
        actual.failImmediate = true;
        assertTrue(tracker.closeAll());
        assertEquals(View.GONE, panel.getVisibility());
        assertNotEquals(0, ((WindowManager.LayoutParams) panel.getLayoutParams()).flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        assertTrue(actual.live.isEmpty());
        assertEquals(1, actual.deferredRemovals);
    }

    @Test public void knownInstalledWindowRemainsTrackedUntilRetriedEvenBeforeFirstFrame() {
        FailingWindows actual = new FailingWindows();
        OverlayWindowTracker tracker = new OverlayWindowTracker(actual);
        View panel = view();
        tracker.addView(panel, params());
        actual.failImmediate = true;
        actual.failDeferred = true;
        assertFalse(tracker.closeAll());
        assertTrue(actual.live.contains(panel));
        actual.failImmediate = false;
        actual.failDeferred = false;
        assertTrue(tracker.closeAll());
        assertTrue(actual.live.isEmpty());
    }

    @Test public void removesActualFrameworkWindowInRobolectric() {
        try (var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup()) {
            android.app.Activity host = activity.get();
            OverlayWindowTracker tracker = new OverlayWindowTracker(host.getWindowManager());
            View panel = new View(host);
            WindowManager.LayoutParams window = new WindowManager.LayoutParams(40, 40,
                    WindowManager.LayoutParams.TYPE_APPLICATION_PANEL, 0, -3);
            window.token = host.getWindow().getDecorView().getWindowToken();
            tracker.addView(panel, window);
            assertNotNull(panel.getParent());
            assertTrue(tracker.closeAll());
            assertNull(panel.getParent());
        }
    }

    @Test public void partialAddStillGetsIndependentRemoval() {
        FailingWindows actual = new FailingWindows();
        OverlayWindowTracker tracker = new OverlayWindowTracker(actual);
        actual.failAddAfterInstall = true;
        View panel = view();
        assertThrows(IllegalStateException.class, () -> tracker.addView(panel, params()));
        assertTrue(tracker.closeAll());
        assertTrue(actual.live.isEmpty());
    }
}

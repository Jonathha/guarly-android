package com.example.ui.zayon;

import android.app.Application;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertArrayEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class GameSpaceCapabilityLoopTest {
    @Test public void finiteRefreshMatchingRetainsExistingToleranceAndAllModes() {
        s20 capabilities = new s20();
        CloudPageMergedRunnable.markRefreshRate(capabilities, 45f);
        assertArrayEquals(new boolean[]{false, false, false, false}, capabilities.a);
        CloudPageMergedRunnable.markRefreshRate(capabilities, 59.94f);
        CloudPageMergedRunnable.markRefreshRate(capabilities, 90f);
        CloudPageMergedRunnable.markRefreshRate(capabilities, 120f);
        CloudPageMergedRunnable.markRefreshRate(capabilities, 144f);
        assertArrayEquals(new boolean[]{true, true, true, true}, capabilities.a);
    }

    @Test public void finiteColorMatchingRetainsExistingModes() {
        s20 capabilities = new s20();
        CloudPageMergedRunnable.markColorMode(capabilities, -1);
        assertArrayEquals(new boolean[]{false, false, false}, capabilities.b);
        CloudPageMergedRunnable.markColorMode(capabilities, GfxProfileApplier.c[0]);
        CloudPageMergedRunnable.markColorMode(capabilities, GfxProfileApplier.c[1]);
        CloudPageMergedRunnable.markColorMode(capabilities, GfxProfileApplier.c[2]);
        assertArrayEquals(new boolean[]{true, true, true}, capabilities.b);
    }
}

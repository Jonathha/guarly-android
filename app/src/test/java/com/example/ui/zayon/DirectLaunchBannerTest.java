package com.example.ui.zayon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import android.app.Activity;
import android.app.Application;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 24, application = Application.class, shadows = CloudResourceFixture.ShadowRuntime.class)
public class DirectLaunchBannerTest {
    @Test public void animationAdvancesExistingFrameClockAndRemovesOnce() {
        try (org.robolectric.android.controller.ActivityController<Activity> host =
                     Robolectric.buildActivity(Activity.class).setup()) {
            AtomicInteger removes = new AtomicInteger();
            s80 banner = new s80(host.get(), "Test", 0, removes::incrementAndGet);
            host.get().setContentView(banner);
            banner.O.run();
            assertTrue(banner.N);
            banner.l.setCurrentPlayTime(1500L);
            assertEquals(1500f, banner.k, 1f);
            assertEquals(0, removes.get());
            banner.P.run(); // second start trigger must not replace the running timeline
            banner.l.end();
            assertEquals(1, removes.get());
        }
    }
}

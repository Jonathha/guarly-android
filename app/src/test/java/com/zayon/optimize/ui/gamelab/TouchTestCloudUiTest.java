package com.zayon.optimize.ui.gamelab;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import com.example.MainActivity;
import com.example.cloud.ui.CloudTouchTestEntry;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.CloudResourceFixture;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.example.ui.zayon.ZyBox;
import java.time.Duration;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** The module's actual screen/controller, not a duplicate layout in the APK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 35}, application = Application.class)
public class TouchTestCloudUiTest {
    @After public void clearSession() { GameSpaceSession.INSTANCE.set(null); }

    private static int dp(Context c, int n) {
        return Math.round(c.getResources().getDisplayMetrics().density * n);
    }

    @Test public void originalHierarchyAndAllControlsAreCreatedByModule() {
        Context c = CloudResourceFixture.resourceContext(RuntimeEnvironment.getApplication());
        FrameLayout root = (FrameLayout) TouchTestLayout.create(c);
        assertEquals(R.id.tt_root, root.getId());
        assertEquals(4, root.getChildCount());
        assertTrue(root.getChildAt(0) instanceof TouchTestView);
        LinearLayout header = root.findViewById(R.id.tt_header);
        assertEquals(3, header.getChildCount());
        assertEquals(Gravity.CENTER_VERTICAL, header.getGravity() & Gravity.VERTICAL_GRAVITY_MASK);
        assertEquals(dp(c, 48), header.getPaddingTop());
        assertEquals(dp(c, 20), header.getPaddingStart());
        assertEquals(dp(c, 40), root.findViewById(R.id.tt_close).getLayoutParams().width);
        ZyBox done = root.findViewById(R.id.tt_done);
        assertEquals(dp(c, 48), done.getLayoutParams().height);
        assertEquals(dp(c, 40), ((FrameLayout.LayoutParams) done.getLayoutParams()).bottomMargin);
        assertEquals(View.GONE, root.findViewById(R.id.tt_result).getVisibility());
        assertEquals(0f, root.findViewById(R.id.tt_result).getAlpha(), .001f);
        for (int id : new int[]{R.id.tt_area, R.id.tt_title, R.id.tt_hint, R.id.tt_metric,
                R.id.tt_ring_box, R.id.tt_ring, R.id.tt_score, R.id.tt_pill, R.id.tt_pill_icon,
                R.id.tt_pill_text, R.id.tt_detail, R.id.tt_retry, R.id.tt_tofix, R.id.tt_close2}) {
            assertNotNull("Missing original ID " + id, root.findViewById(id));
        }
    }

    @Test public void realGridTouchUpdatesMetricAndPersistsResultThenRetryResets() {
        Intent intent = new Intent().putExtra("test", 0);
        try (ActivityController<ComponentActivity> activity = Robolectric.buildActivity(ComponentActivity.class, intent).setup()) {
            ComponentActivity host = activity.get();
            TouchTestController feature = new TouchTestController(CloudResourceFixture.resourceContext(host));
            feature.create(host);
            try {
                feature.pause();
                TouchTestView area = host.findViewById(R.id.tt_area);
                area.layout(0, 0, 600, 1100);
                long now = SystemClock.uptimeMillis();
                MotionEvent event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 50, 50, 0);
                try { assertTrue(area.onTouchEvent(event)); }
                finally { event.recycle(); }
                assertEquals(1, area.N);
                assertEquals("2%", ((TextView) host.findViewById(R.id.tt_metric)).getText().toString());
                assertTrue(host.findViewById(R.id.tt_done).performClick());
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(701));
                assertEquals(View.VISIBLE, host.findViewById(R.id.tt_result).getVisibility());
                assertTrue(host.getSharedPreferences("zayon_touch_test", Context.MODE_PRIVATE).getBoolean("grid_has", false));
                assertEquals(2, host.getSharedPreferences("zayon_touch_test", Context.MODE_PRIVATE).getInt("grid_n", -1));
                assertTrue(host.getSharedPreferences("ff_touch_test", Context.MODE_PRIVATE).getBoolean("mode_0_has", false));
                assertTrue(host.findViewById(R.id.tt_retry).performClick());
                assertEquals(0, area.N);
                assertEquals(View.GONE, host.findViewById(R.id.tt_result).getVisibility());
                assertFalse(feature.M);
            } finally {
                feature.dispose();
                assertNull(feature.G.I);
                assertFalse(feature.G.K);
            }
        }
    }

    @Test public void allModesRetainTitleHintAndDoneVisibility() {
        for (int mode = 0; mode < 5; mode++) {
            Intent intent = new Intent().putExtra("test", mode).putExtra("max_fingers", 7);
            try (ActivityController<ComponentActivity> activity = Robolectric.buildActivity(ComponentActivity.class, intent).setup()) {
                ComponentActivity host = activity.get();
                Context ui = CloudResourceFixture.resourceContext(host);
                TouchTestController feature = new TouchTestController(ui);
                feature.create(host);
                try {
                    feature.pause();
                    assertEquals(mode, feature.K);
                    assertEquals(7, feature.L);
                    assertEquals(mode, feature.G.H);
                    assertEquals(ui.getString(TouchTestController.P[mode]), ((TextView) host.findViewById(R.id.tt_title)).getText().toString());
                    assertEquals(ui.getString(TouchTestController.Q[mode]), ((TextView) host.findViewById(R.id.tt_hint)).getText().toString());
                    assertEquals(mode == 1 ? View.GONE : View.VISIBLE, host.findViewById(R.id.tt_done).getVisibility());
                    assertEquals(View.GONE, host.findViewById(R.id.tt_tofix).getVisibility());
                } finally { feature.dispose(); }
            }
        }
    }

    @Test public void restoredNativeActivityWithoutPinnedSessionReturnsToNormalMainLoader() {
        try (ActivityController<TouchTestActivity> screen = Robolectric.buildActivity(TouchTestActivity.class).create()) {
            assertTrue(screen.get().isFinishing());
            Intent next = shadowOf(screen.get()).getNextStartedActivity();
            assertNotNull(next);
            assertEquals(MainActivity.class.getName(), next.getComponent().getClassName());
            assertNull(screen.get().findViewById(R.id.tt_area));
        }
    }

    @Implements(className = "com.example.cloud.ui.CloudUiRuntime")
    public static class TouchFeature {
        static boolean disposed;
        @Implementation protected static <T> T createFeature(String name, Class<T> expected) {
            assertEquals("com.zayon.optimize.ui.gamelab.TouchTestController", name);
            return expected.cast(new CloudTouchTestEntry() {
                @Override public void create(ComponentActivity host) {}
                @Override public void resume() {}
                @Override public void pause() {}
                @Override public void dispose() { disposed = true; }
            });
        }
    }

    @Test @Config(shadows = {TouchFeature.class})
    public void visibleTouchTestClosesAndDisposesFeatureWhenGrantCleared() {
        TouchFeature.disposed = false;
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(
                System.currentTimeMillis() + 60_000L, SystemClock.elapsedRealtime() + 60_000L));
        try (ActivityController<TouchTestActivity> screen = Robolectric.buildActivity(TouchTestActivity.class).setup()) {
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(screen.get().isFinishing());
            GameSpaceSession.INSTANCE.set(null);
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(TouchFeature.disposed);
            assertTrue(screen.get().isFinishing());
            Intent next = shadowOf(screen.get()).getNextStartedActivity();
            assertNotNull(next);
            assertEquals(MainActivity.class.getName(), next.getComponent().getClassName());
        }
    }
}

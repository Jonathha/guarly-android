package com.example.ui.zayon;

import android.app.AppOpsManager;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.FrameLayout;
import com.example.cloud.ui.CloudGameSpaceEntry;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy;
import com.example.license.GameSpaceBilling;
import com.example.license.GameSpaceLaunchOwnership;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import java.lang.reflect.Field;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowToast;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Executes actual host Billing early returns with a recording presentation.
 * No network, paid start or third-party game is invoked. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, shadows = {
        GameLaunchSheetTest.Core.class, GameSpaceBillingFeedbackTest.Feature.class })
public class GameSpaceBillingFeedbackTest {
    private static final String GAME = "test.game";

    @Implements(className = "com.example.cloud.ui.CloudUiRuntime")
    public static class Feature {
        static Screen latest;
        @Implementation protected static CloudGameSpaceLaunchPolicy gameSpaceLaunchPolicyOrNull() {
            return new GameSpaceRestartFlowTest.FixturePolicy();
        }
        @Implementation protected static Context resourceContext(Context base) {
            return CloudResourceFixture.resourceContext(base);
        }
        @Implementation protected static <T> T createFeature(String name, Class<T> expected) {
            latest = new Screen();
            return expected.cast(latest);
        }
    }

    static final class Screen implements CloudGameSpaceEntry {
        boolean enabled = true;
        boolean failProgress;
        String kind = "", text = "";
        @Override public void create(GameSpaceActivity activity, Bundle state) {
            activity.setContentView(new FrameLayout(activity));
        }
        @Override public void resumed() {}
        @Override public void configurationChanged(android.content.res.Configuration config) {}
        @Override public void paused() {}
        @Override public void stopped() {}
        @Override public void destroyed() {}
        @Override public void save(Bundle state) {}
        @Override public boolean back() { return false; }
        @Override public void showRestartChoice(String pkg) {}
        @Override public void refreshBalance() {}
        @Override public void requestSelectedLaunch() {}
        @Override public void setStartEnabled(boolean enabled) { this.enabled=enabled; }
        @Override public void showNotice(String kind,int color,String text) {
            if (failProgress && "launch_progress".equals(kind)) throw new IllegalStateException("test draw failure");
            this.kind=kind; this.text=text;
        }
        @Override public void capabilities(boolean available,GfxDeviceCapabilities capabilities) {}
    }

    @Before public void setUp() {
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(
                System.currentTimeMillis() + 60_000L, SystemClock.elapsedRealtime() + 60_000L));
        ShadowSettings.setCanDrawOverlays(true);
        ShadowToast.reset();
    }

    @After public void tearDown() {
        GameSpaceSession.INSTANCE.set(null);
        ShadowSettings.setCanDrawOverlays(false);
    }

    private ActivityController<GameSpaceActivity> screen() {
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), GameSpaceActivity.class);
        intent.putExtra("com.zayon.optimize.GAME_ID", GAME);
        return Robolectric.buildActivity(GameSpaceActivity.class, intent).setup();
    }

    private void preflight(GameSpaceActivity activity) {
        assertTrue(activity.setStartEnabled(false));
        activity.showLaunchProgress();
        assertFalse(Feature.latest.enabled);
        assertEquals("launch_progress", Feature.latest.kind);
        assertEquals("Confirmando...", Feature.latest.text);
    }

    private void authorize(GameSpaceActivity activity) {
        activity.billing.authorize(GAME, () -> fail("Unexpected authorized launch"));
    }

    private void assertIssue(String contains) {
        assertTrue(Feature.latest.enabled);
        assertEquals("launch_issue", Feature.latest.kind);
        assertTrue(Feature.latest.text, Feature.latest.text.contains(contains));
        assertEquals(0, ShadowToast.shownToastCount());
    }

    private void usage(GameSpaceActivity activity, int mode) {
        AppOpsManager ops = (AppOpsManager) activity.getSystemService(Context.APP_OPS_SERVICE);
        shadowOf(ops).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                activity.getPackageName(), mode);
    }

    @Test public void invalidSessionClosesVisibleGameSpaceWithoutAuthorizingOrShowingToast() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            GameSpaceSession.INSTANCE.set(null);
            shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(activity.isFinishing());
            assertFalse(activity.hasSessionAccess());
            authorize(activity);
            assertTrue(Feature.latest.enabled);
            assertEquals("launch_clear", Feature.latest.kind);
            assertEquals(0, ShadowToast.shownToastCount());
        }
    }

    @Test public void overlayDeniedReleasesButtonAndShowsOwnMessage() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            ShadowSettings.setCanDrawOverlays(false);
            authorize(activity);
            assertIssue("sobreposição");
        }
    }

    @Test public void usagePermissionOpensSettingsWithoutLockingNextAttempt() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            usage(activity, AppOpsManager.MODE_IGNORED);
            authorize(activity);
            assertIssue("dados de uso");
            assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS,
                    shadowOf(activity).getNextStartedActivity().getAction());
        }
    }

    @Test public void existingGlobalReservationDoesNotLeaveButtonDisabled() throws Exception {
        // Simulate an earlier still-owned request locally, not a network request or a real debit.
        Field field = GameSpaceBilling.class.getDeclaredField("ownership");
        field.setAccessible(true);
        GameSpaceLaunchOwnership guard = (GameSpaceLaunchOwnership) field.get(null);
        GameSpaceLaunchOwnership.Attempt held = guard.acquire();
        assertNotNull(held);
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            usage(activity, AppOpsManager.MODE_ALLOWED);
            authorize(activity);
            assertIssue("Aguarde");
        } finally { held.finishIfUnprepared(); }
    }

    @Test public void failedProgressPresentationReleasesReservationBeforeRequest() throws Exception {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            usage(activity, AppOpsManager.MODE_ALLOWED);
            assertTrue(activity.setStartEnabled(false));
            Feature.latest.failProgress = true;
            authorize(activity);
            assertTrue(activity.isFinishing());
            assertFalse(activity.w0);
            // No server job owns this attempt after presentation failure.
            Field field = GameSpaceBilling.class.getDeclaredField("ownership");
            field.setAccessible(true);
            GameSpaceLaunchOwnership guard = (GameSpaceLaunchOwnership) field.get(null);
            GameSpaceLaunchOwnership.Attempt next = guard.acquire();
            assertNotNull(next);
            next.finishIfUnprepared();
            assertEquals(activity.getString(com.example.R.string.gs_open_failed), ShadowToast.getTextOfLatestToast());
            assertEquals(1, ShadowToast.shownToastCount());
        }
    }

    @Test public void duplicateDuringActivePreparationDoesNotClearOrReplaceProgress() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            activity.w0 = true;
            authorize(activity);
            assertFalse(Feature.latest.enabled);
            assertEquals("launch_progress", Feature.latest.kind);
            assertEquals(0, ShadowToast.shownToastCount());
            activity.w0 = false;
        }
    }

    @Test public void backgroundRejectionClearsProgressWithoutNativePopup() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            preflight(activity);
            controller.pause();
            authorize(activity);
            assertTrue(Feature.latest.enabled);
            assertEquals("launch_clear", Feature.latest.kind);
            assertEquals(0, ShadowToast.shownToastCount());
        }
    }
}

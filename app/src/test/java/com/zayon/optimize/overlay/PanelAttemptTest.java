package com.zayon.optimize.overlay;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import com.example.data.logs.AppLogStore;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.example.ui.zayon.GameSpaceActionRunnable;
import com.example.ui.zayon.OverlayPanelController;
import com.example.ui.zayon.CloudResourceFixture;
import com.example.cloud.ui.CloudOverlayEntry;
import com.example.cloud.features.RealCloudOverlayEntry;
import com.example.ui.zayon.ew0;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import com.example.ui.zayon.jv4;
import com.zayon.optimize.core.ZyCore;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowSettings;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class, shadows = {PanelAttemptTest.Core.class, CloudResourceFixture.ShadowRuntime.class})
public class PanelAttemptTest {
    @Implements(ZyCore.class)
    public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String sync() { throw new AssertionError("sync"); }
        @Implementation protected static boolean featureActive(int id) {
            assertNotEquals("Painel consultou a autorização antiga", 0, id);
            return false;
        }
        @Implementation protected static int[] featureInfo(int id) { throw new AssertionError("featureInfo"); }
        @Implementation protected static int featureOpen(int id, String target) { throw new AssertionError("featureOpen"); }
        @Implementation protected static int featureContinue(int id) { throw new AssertionError("featureContinue"); }
        @Implementation protected static String featurePermit(int id) { throw new AssertionError("featurePermit"); }
    }

    /** Test-only entry fixture uses the actual compiled module implementation.
     * Production still loads only the verified, process-pinned DEX generation. */
    public static class TestOverlayService extends OverlayService {
        @Override protected CloudOverlayEntry createOverlayEntry() { return new RealCloudOverlayEntry(); }
    }

    private static OverlayPanelController overlay(OverlayService service) {
        return org.robolectric.util.ReflectionHelpers.getField(service, "h");
    }

    /** Fault-injection only: real render tests still use TestOverlayService above. */
    public static class FailingVisibilityService extends OverlayService {
        @Override protected CloudOverlayEntry createOverlayEntry() {
            return (service, windows, packageName, stop, requestedAt) ->
                    new com.example.cloud.ui.CloudOverlaySession() {
                        @Override public void start(java.util.function.Consumer<View> attached) {
                            attached.accept(new View(service));
                        }
                        @Override public boolean isVisible() { throw new LinkageError("injected visibility"); }
                        @Override public void configurationChanged(android.content.res.Configuration configuration) {}
                        @Override public void close(boolean relaunch) {}
                    };
        }
    }

    @Test @Config(sdk = 35)
    public void visibilityFailureCannotPreventGrantExpiryStop() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        var controller = Robolectric.buildService(FailingVisibilityService.class, host.request).create();
        try {
            controller.startCommand(0, 1);
            assertTrue(OverlayService.p);
            GameSpaceSession.INSTANCE.set(null);
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(shadowOf(controller.get()).isStoppedBySelf());
            assertEquals("session_expired", controller.get().n);
        } finally {
            controller.destroy();
        }
    }

    public static class TestActivity extends Activity {
        int games, services;
        boolean deny, returnNull;
        Intent request;

        @Override public ComponentName startForegroundService(Intent intent) {
            services++;
            if (deny) throw new SecurityException();
            if (returnNull) return null;
            request = intent;
            return intent.getComponent();
        }
        @Override public void startActivity(Intent intent) { games++; }
    }

    private static void confirm(long durationMs) {
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(
                System.currentTimeMillis() + durationMs, SystemClock.elapsedRealtime() + durationMs));
    }

    @Before public void confirmedSession() {
        confirm(60_000);
    }

    @After public void reset() {
        GameSpaceSession.INSTANCE.set(null);
        PanelAttempt.current = null;
        ShadowSettings.setCanDrawOverlays(false);
    }

    @Test public void copiedLogDistinguishesChecksFromAndroidServiceFailure() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        AppLogStore.install(host);
        ShadowSettings.setCanDrawOverlays(false);
        assertFalse(PanelAttempt.begin(host, "test.game", () -> true));
        ShadowSettings.setCanDrawOverlays(true);
        GameSpaceSession.INSTANCE.set(null);
        assertFalse(PanelAttempt.begin(host, "test.game", () -> true));
        assertEquals(0, host.services);
        confirm(60_000);
        host.returnNull = true;
        assertFalse(PanelAttempt.begin(host, "test.game", () -> true));
        assertEquals(1, host.services);
        String copy = AppLogStore.buildCopyPayload(host).getText();
        assertTrue(copy, copy.contains("Settings.canDrawOverlays=false"));
        assertTrue(copy, copy.contains("GameSpaceSession.confirmed=false"));
        assertTrue(copy, copy.contains("startForegroundService=null"));
    }

    @Test @Config(sdk = 35)
    public void serviceLogsWhyItStoppedBeforeFirstFrame() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        AppLogStore.install(host);
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        GameSpaceSession.INSTANCE.set(null);
        var controller = Robolectric.buildService(TestOverlayService.class, host.request).create();
        try {
            controller.startCommand(0, 1);
            assertNull(overlay(controller.get()));
        } finally {
            controller.destroy();
        }
        String copy = AppLogStore.buildCopyPayload(host).getText();
        assertTrue(copy, copy.contains("OverlayService.onDestroy: session_expired"));
        assertFalse(copy.contains("Bolinha visível"));
    }

    @Test @Config(sdk = 35)
    public void authorizedAndroid15ServiceShowsTheBallAfterGameResume() throws Exception {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        AppLogStore.install(host);
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        var controller = Robolectric.buildService(TestOverlayService.class, host.request).create();
        try {
            var usage = controller.get().getSystemService(android.app.usage.UsageStatsManager.class);
            shadowOf(usage).addEvent("test.game", System.currentTimeMillis(), android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED);
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1));
            controller.startCommand(0, 1);
            OverlayService service = controller.get();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(AppLogStore.buildCopyPayload(host).getText(), OverlayService.p);
            assertTrue(overlay(service).w.isAttachedToWindow());
            // Drain the foreground query, then advance through the intro animation.
            overlay(service).m.submit(() -> {}).get(5, java.util.concurrent.TimeUnit.SECONDS);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
            String copy = AppLogStore.buildCopyPayload(host).getText();
            assertTrue(copy, overlay(service).w.isShown());
            assertTrue(copy, copy.contains("Bolinha visível"));
            assertFalse(copy.contains("Bolinha visível: test.game"));
            GameSpaceSession.INSTANCE.set(null);
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(shadowOf(service).isStoppedBySelf());
        } finally {
            controller.destroy();
        }
    }

    @Test @Config(sdk = 35)
    public void renewalUsesNewGuarlyDeadlineAndStopsAtExpiry() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        confirm(10_000);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        var controller = Robolectric.buildService(TestOverlayService.class, host.request).create();
        try {
            controller.startCommand(0, 1);
            var main = shadowOf(Looper.getMainLooper());
            var service = shadowOf(controller.get());
            GameSpaceSession.INSTANCE.set(null);
            confirm(20_000);
            main.idleFor(java.time.Duration.ofSeconds(11));
            assertFalse(service.isStoppedBySelf());
            main.idleFor(java.time.Duration.ofSeconds(10));
            assertTrue(service.isStoppedBySelf());
        } finally {
            controller.destroy();
        }
    }

    @Test public void gameSpacePreparesLaunchWithoutLegacyServer() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        new ew0(15, null).run();
        var screen = Robolectric.buildActivity(GameSpaceActivity.class).get();
        screen.w0 = true;
        new GameSpaceActionRunnable(screen, host, "test.game", 0).run();
        screen.v0 = true; // Close before the posted callback would initiate billing.
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(screen.w0);
    }

    @Test public void mismatchedGameCannotUseTheStandaloneOverlay() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        OverlayLauncher.INSTANCE.setEnabled(host, true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        host.request.putExtra("com.zayon.optimize.overlay.PACKAGE", "other.game");
        var controller = Robolectric.buildService(TestOverlayService.class, host.request).create();
        try {
            controller.startCommand(0, 1);
            assertNull(overlay(controller.get()));
            assertTrue(shadowOf(controller.get()).isStoppedBySelf());
            assertEquals("invalid_attempt", controller.get().n);
        } finally {
            controller.destroy();
            OverlayLauncher.INSTANCE.setEnabled(host, false);
        }
    }

    @Test public void standaloneOverlayNeedsACurrentGuarlySession() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        OverlayLauncher.INSTANCE.setEnabled(host, true);
        try {
            Intent direct = new Intent(host, OverlayService.class);
            var service = Robolectric.buildService(TestOverlayService.class, direct).create();
            try {
                service.startCommand(0, 1);
                assertNotNull(overlay(service.get()));
            } finally {
                service.destroy();
            }
            GameSpaceSession.INSTANCE.set(null);
            var denied = Robolectric.buildService(TestOverlayService.class, direct).create();
            try {
                denied.startCommand(0, 2);
                assertNull(overlay(denied.get()));
                assertEquals("session_expired", denied.get().n);
            } finally {
                denied.destroy();
            }
        } finally {
            OverlayLauncher.INSTANCE.setEnabled(host, false);
        }
    }

    @Test public void failureBeforeWindowAllowsOnlyPanelForConfirmedGame() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        ComponentName game = new ComponentName("test.game", "test.game.TestActivity");
        shadowOf(host.getPackageManager()).addActivityIfNotPresent(game);
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LAUNCHER);
        shadowOf(host.getPackageManager()).addIntentFilterForActivity(game, filter);
        host.deny = true;
        assertEquals(1, jv4.g(host, "test.game", () -> true));
        PanelAttempt first = PanelAttempt.current;
        assertFalse(first.canRetry());
        first.gameOpened();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(first.canRetry());
        host.deny = false;
        first.retry(host);
        first.retry(host);
        assertEquals(2, host.services);
        PanelAttempt second = PanelAttempt.from(host.request);
        assertNotNull(second);
        second.serviceStarted = true;
        second.failed(host, "panel_start_failed");
        assertTrue(second.canRetry());
        second.retry(host);
        assertEquals(3, host.services);
        assertEquals(1, host.games);
    }

    @Test public void runningServiceWithoutFirstDisplayAllowsRetryOnReturn() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        PanelAttempt attempt = PanelAttempt.from(host.request);
        attempt.serviceStarted = true;
        View ball = new View(host);
        ball.setVisibility(View.INVISIBLE);
        host.setContentView(ball);
        ball.layout(0, 0, 40, 40);
        attempt.watch(ball);
        ball.getViewTreeObserver().dispatchOnPreDraw();
        assertFalse(attempt.canRetry());
        attempt.gameOpened();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(attempt.canRetry());

        ball.setVisibility(View.VISIBLE);
        ball.getViewTreeObserver().dispatchOnPreDraw();
        assertFalse(attempt.canRetry());
        ball.setVisibility(View.INVISIBLE);
        assertFalse(attempt.canRetry());
    }

    @Test public void visibleBallAndExpiredSessionDoNotOfferRetry() {
        TestActivity host = Robolectric.buildActivity(TestActivity.class).setup().get();
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(PanelAttempt.begin(host, "test.game", () -> true));
        PanelAttempt attempt = PanelAttempt.from(host.request);
        View ball = new View(host);
        host.setContentView(ball);
        ball.layout(0, 0, 40, 40);
        attempt.watch(ball);
        ball.getViewTreeObserver().dispatchOnPreDraw();
        attempt.stopped(host, "service_stopped");
        assertNull(PanelAttempt.current);
        assertFalse(PanelAttempt.begin(host, "test.game", () -> false));
        PanelAttempt.current.gameOpened();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(PanelAttempt.current.canRetry());
        assertEquals(1, host.services);
    }
}

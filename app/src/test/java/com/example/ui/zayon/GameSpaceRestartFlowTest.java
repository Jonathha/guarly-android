package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Bundle;
import android.widget.FrameLayout;
import com.example.cloud.ui.CloudGameSpaceEntry;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy;
import com.example.license.GameSpaceBilling;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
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
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Real installed Activity/restart probe ownership with a controlled cloud
 * presentation callback and billing boundary. Actual module layout/draw is
 * verified separately on Android; this fixture is not a visual test. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, shadows = {
        GameLaunchSheetTest.Core.class, GameSpaceRestartFlowTest.Probe.class,
        GameSpaceRestartFlowTest.Billing.class, GameSpaceRestartFlowTest.Feature.class })
public class GameSpaceRestartFlowTest {
    private static final String GAME = "test.game";
    private static final String MARKER = "__GUARLY_RESTART_STATUS__:";

    @Implements(GameSpaceRestartProbe.class)
    public static class Probe {
        static GameSpaceRestartProbe.Result result;
        static boolean deferred;
        static int starts, shellCalls;
        static final List<Runnable> queued = new ArrayList<>();

        @Implementation protected static GameSpaceRestartProbe.Request start(
                Context context, String pkg, Handler main, Consumer<GameSpaceRestartProbe.Result> callback) {
            starts++;
            return GameSpaceRestartProbe.start(pkg, 10123, main, (command, lines, end) -> {
                shellCalls++;
                if (result == GameSpaceRestartProbe.Result.RUNNING) {
                    lines.b("123");
                    lines.b(MARKER + "0:ps");
                } else if (result == GameSpaceRestartProbe.Result.STOPPED) {
                    lines.b(MARKER + "1:activity");
                } else {
                    lines.b(MARKER + "2:unverified");
                }
                end.run();
                return new GameSpaceRestartProbeTest.Handle();
            }, deferred ? queued::add : Runnable::run, 100L, callback);
        }
    }

    @Implements(GameSpaceBilling.class)
    public static class Billing {
        static final List<String> targets = new ArrayList<>();
        @Implementation protected void authorize(String target, Runnable proceed) {
            targets.add(target);
            // No real license/credits/server or game dispatch in the local unit test.
        }
    }

    @Implements(className = "com.example.cloud.ui.CloudUiRuntime")
    public static class Feature {
        static Screen latest;
        static FixturePolicy policy;
        @Implementation protected static CloudGameSpaceLaunchPolicy gameSpaceLaunchPolicyOrNull() {
            return policy;
        }
        @Implementation protected static android.content.Context resourceContext(android.content.Context base) {
            return CloudResourceFixture.resourceContext(base);
        }
        @Implementation protected static <T> T createFeature(String name, Class<T> expected) {
            assertEquals("com.example.cloud.features.RealCloudGameSpaceEntry",name);
            latest = new Screen();
            return expected.cast(latest);
        }
    }

    /** Only the real module implements product decisions in production.
     * This fixture intentionally provides alternate/incompatible proposals. */
    static class FixturePolicy implements CloudGameSpaceLaunchPolicy {
        Decision override;
        boolean fail;
        @Override public boolean wantsGraphics(boolean nonNeutral, boolean overlayMode,
                                               boolean supportedTexture, boolean savedProfile) {
            if (fail) throw new IllegalStateException("policy fixture");
            return GameSpaceLaunchPolicyBoundary.hasGraphicsIntent(nonNeutral, overlayMode, supportedTexture, savedProfile);
        }
        @Override public Decision afterProbe(boolean requested, CloudGameSpaceLaunchPolicy.Probe probe, boolean pending) {
            if (fail) throw new IllegalStateException("policy fixture");
            return override == null ? GameSpaceLaunchPolicyBoundary.recovery(requested, probe, pending) : override;
        }
    }

    static final class Screen implements CloudGameSpaceEntry {
        GameSpaceActivity host;
        String pending;
        int dialogs;
        boolean startEnabled = true;
        final List<String> notices = new ArrayList<>();
        android.content.res.Configuration configuration;
        @Override public void create(GameSpaceActivity activity, Bundle state) {
            host=activity;
            host.setContentView(new FrameLayout(activity));
        }
        @Override public void resumed() {}
        @Override public void configurationChanged(android.content.res.Configuration config) {
            configuration=new android.content.res.Configuration(config);
        }
        @Override public void paused() {}
        @Override public void stopped() {}
        @Override public void destroyed() { pending=null; }
        @Override public void save(Bundle state) {}
        @Override public boolean back() {
            if(pending==null)return false;
            pending=null; return true;
        }
        @Override public void showRestartChoice(String pkg) {
            if(pending==null){pending=pkg;dialogs++;}
        }
        void choose(boolean restart) {
            assertNotNull(pending);
            String pkg=pending; pending=null;
            host.B(pkg,restart);
        }
        @Override public void refreshBalance() {}
        @Override public void requestSelectedLaunch() {}
        @Override public void setStartEnabled(boolean enabled) { startEnabled=enabled; }
        @Override public void showNotice(String kind,int color,String text) { notices.add(kind); }
        @Override public void capabilities(boolean available,GfxDeviceCapabilities capabilities) {}
    }

    @Before public void setup() {
        Probe.result = GameSpaceRestartProbe.Result.RUNNING;
        Probe.deferred = false;
        Probe.starts = 0;
        Probe.shellCalls = 0;
        Probe.queued.clear();
        Billing.targets.clear();
        Feature.latest=null;
        Feature.policy=new FixturePolicy();
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(
                System.currentTimeMillis() + 60_000L, SystemClock.elapsedRealtime() + 60_000L));
        ShadowSettings.setCanDrawOverlays(true);
    }

    @After public void cleanup() {
        GameSpaceSession.INSTANCE.set(null);
        ShadowSettings.setCanDrawOverlays(false);
    }

    private ActivityController<GameSpaceActivity> screen() {
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), GameSpaceActivity.class);
        intent.putExtra("com.zayon.optimize.GAME_ID", GAME);
        return Robolectric.buildActivity(GameSpaceActivity.class, intent).setup();
    }

    private void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    @Test public void cloudPolicyCanSelectOrdinaryLaunchForRunningGameButAuthorizationStaysHostOwned() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            Feature.policy.override = CloudGameSpaceLaunchPolicy.Decision.PLAY_ONLY;
            activity.G(GAME, true);
            idle();
            assertEquals(1, Probe.starts);
            assertNull(Feature.latest.pending);
            assertEquals(List.of("launch_progress"), Feature.latest.notices);
            assertEquals(List.of(GAME), Billing.targets);
        }
    }

    @Test public void incompatibleOrThrowingPolicyRetainsOldSafeDecision() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            Probe.result = GameSpaceRestartProbe.Result.UNKNOWN;
            Feature.policy.override = CloudGameSpaceLaunchPolicy.Decision.GRAPHICS_START;
            activity.G(GAME, true);
            idle();
            assertNull(Feature.latest.pending);
            assertEquals(List.of(GAME), Billing.targets);
            Feature.policy.fail=true;
            Probe.result = GameSpaceRestartProbe.Result.RUNNING;
            activity.G(GAME, true);
            idle();
            assertEquals(GAME, Feature.latest.pending);
            assertEquals(List.of(GAME), Billing.targets);
            assertTrue(activity.chooseGraphicsPolicy(true,false,false,false));
            assertFalse(activity.chooseGraphicsPolicy(false,false,false,false));
        }
    }

    @Test public void confirmedRunningRequestsOneCloudChoiceAndSkipAuthorizesOnce() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            assertTrue(activity.t0);
            activity.G(GAME, true);
            activity.G("other.game", true);
            idle();
            assertEquals(1, Probe.starts);
            assertEquals(1,Feature.latest.dialogs);
            assertEquals(GAME,Feature.latest.pending);
            assertTrue(Feature.latest.notices.isEmpty());
            assertTrue(Feature.latest.startEnabled);
            assertTrue(Billing.targets.isEmpty());
            Feature.latest.choose(false);
            assertNull(Feature.latest.pending);
            assertEquals(List.of("launch_progress"),Feature.latest.notices);
            assertEquals(List.of(GAME), Billing.targets);
        }
    }

    @Test public void confirmedRunningChoiceCancelDoesNotAuthorizeAndRetryCanConfirm() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            activity.G(GAME, true);
            idle();
            assertNotNull(Feature.latest.pending);
            assertTrue(Feature.latest.notices.isEmpty());
            activity.onBackPressed();
            assertNull(Feature.latest.pending);
            assertTrue(Billing.targets.isEmpty());
            activity.G(GAME, true);
            idle();
            assertNotNull(Feature.latest.pending);
            Feature.latest.choose(true);
            assertNull(Feature.latest.pending);
            assertEquals(List.of("launch_progress"),Feature.latest.notices);
            assertEquals(List.of(GAME), Billing.targets);
            assertEquals(2, Probe.starts);
        }
    }

    @Test public void stoppedAndUnavailableBothReachExistingAuthorizationWithoutFakeModal() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            Probe.result = GameSpaceRestartProbe.Result.STOPPED;
            activity.G(GAME, true);
            idle();
            assertNull(Feature.latest.pending);
            assertEquals(List.of(GAME), Billing.targets);
            assertEquals(List.of("launch_progress"),Feature.latest.notices);
            Probe.result = GameSpaceRestartProbe.Result.UNKNOWN;
            activity.G(GAME, true);
            idle();
            assertNull(Feature.latest.pending);
            assertEquals(List.of(GAME, GAME), Billing.targets);
            assertEquals(List.of("launch_progress","launch_progress"),Feature.latest.notices);
        }
    }

    @Test public void uncertainExplicitStopBlocksOnlySameGameAndAllowsRetryAfterRecovery() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            android.content.SharedPreferences pending = activity.getSharedPreferences("guarly_pending_restart", 0);
            pending.edit().putString(GAME, "DISPATCH:0123456789abcdef0123456789abcdef:42").commit();
            try {
                Probe.result = GameSpaceRestartProbe.Result.UNKNOWN;
                Feature.policy.override=CloudGameSpaceLaunchPolicy.Decision.PLAY_ONLY;
                activity.G(GAME, false); // even normal launch must not race a possible late stop
                idle();
                assertTrue(Billing.targets.isEmpty());
                assertTrue(Feature.latest.startEnabled);
                assertTrue(Feature.latest.notices.contains("launch_issue"));
                activity.G("other.game", false);
                idle();
                assertEquals(List.of("other.game"), Billing.targets);
                pending.edit().remove(GAME).commit(); // proven recovery by coordinator
                activity.G(GAME, false);
                idle();
                assertEquals(List.of("other.game", GAME), Billing.targets);
            } finally { pending.edit().clear().commit(); }
        }
    }

    @Test public void watchdogResolvesPendingCheckOnceAndLateWorkerCannotAuthorizeAgain() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            Probe.deferred = true;
            activity.G(GAME, true);
            assertTrue(activity.w0);
            assertTrue(Feature.latest.notices.isEmpty());
            assertTrue(Billing.targets.isEmpty());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(101));
            assertFalse(activity.w0);
            assertEquals(List.of(GAME), Billing.targets);
            assertNull(Feature.latest.pending);
            Probe.queued.get(0).run();
            idle();
            assertEquals(0, Probe.shellCalls);
            assertEquals(List.of(GAME), Billing.targets);
        }
    }

    @Test public void leavingActivityCancelsItsProbeAndDoesNotAuthorizeLateCompletion() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            Probe.deferred = true;
            activity.G(GAME, true);
            controller.pause();
            assertFalse(activity.w0);
            assertTrue(Feature.latest.startEnabled);
            assertTrue(Feature.latest.notices.isEmpty());
            Probe.queued.get(0).run();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
            assertTrue(Billing.targets.isEmpty());
            assertNull(Feature.latest.pending);
            controller.resume();
            Probe.deferred = false;
            Probe.result = GameSpaceRestartProbe.Result.STOPPED;
            activity.G(GAME, true);
            idle();
            assertEquals(List.of(GAME), Billing.targets);
        }
    }

    @Test public void configurationChangeRetainsPendingChoiceAndForwardsToSamePresentation() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity=controller.get();
            activity.G(GAME,true);
            idle();
            Screen original=Feature.latest;
            assertEquals(GAME,original.pending);
            android.content.res.Configuration changed=new android.content.res.Configuration(activity.getResources().getConfiguration());
            changed.orientation=android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            changed.screenWidthDp=800;
            activity.onConfigurationChanged(changed);
            assertSame(original,Feature.latest);
            assertNotNull(original.configuration);
            assertEquals(changed.orientation,original.configuration.orientation);
            assertEquals(changed.screenWidthDp,original.configuration.screenWidthDp);
            assertEquals(GAME,original.pending);
            assertTrue(Billing.targets.isEmpty());
            original.choose(false);
            assertEquals(List.of(GAME),Billing.targets);
        }
    }

    @Test public void finishingScreenBeforeResultDoesNotAuthorize() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            activity.G(GAME, true);
            activity.finish();
            idle();
            assertNull(Feature.latest.pending);
            assertTrue(Billing.targets.isEmpty());
        }
    }

    @Test public void clearingGrantClosesVisibleGameSpaceAndPendingRestartCannotAuthorize() {
        try (ActivityController<GameSpaceActivity> controller = screen()) {
            GameSpaceActivity activity = controller.get();
            activity.G(GAME, true);
            idle();
            assertEquals(GAME, Feature.latest.pending);
            assertTrue(Billing.targets.isEmpty());
            GameSpaceSession.INSTANCE.set(null);
            idle();
            assertTrue(activity.isFinishing());
            assertFalse(activity.hasSessionAccess());
            activity.B(GAME, false);
            assertTrue(Billing.targets.isEmpty());
        }
    }
}

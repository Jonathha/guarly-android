package com.example.ui.zayon;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.zayon.optimize.overlay.PanelAttempt;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Actual host dispatch boundary: a refused launch is different from a
 * failing startActivity invocation, which may have reached Android. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class GameSpaceDispatchBoundaryTest {
    private static final String GAME = "test.game";

    public static class Host extends Activity {
        int calls;
        boolean throwStart;
        @Override public ComponentName startForegroundService(Intent intent) {
            throw new SecurityException("Panel fixture refused");
        }
        @Override public void startActivity(Intent intent) {
            calls++;
            if (throwStart) throw new RuntimeException("Uncertain dispatch");
        }
    }

    @Before public void before() {
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(
                System.currentTimeMillis() + 60_000L, SystemClock.elapsedRealtime() + 60_000L));
        ShadowSettings.setCanDrawOverlays(true);
        PanelAttempt.current = null;
        PanelAttempt.onChange = null;
    }

    @After public void after() {
        GameSpaceSession.INSTANCE.set(null);
        ShadowSettings.setCanDrawOverlays(false);
        PanelAttempt.current = null;
    }

    private Host host() {
        Host host = Robolectric.buildActivity(Host.class).setup().get();
        ComponentName game = new ComponentName(GAME, GAME + ".Home");
        shadowOf(host.getPackageManager()).addActivityIfNotPresent(game);
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LAUNCHER);
        shadowOf(host.getPackageManager()).addIntentFilterForActivity(game, filter);
        return host;
    }

    @Test public void missingTargetOrRevokedFinalGuardDoesNotMarkIntentBoundary() {
        Host host = host();
        AtomicInteger attempted = new AtomicInteger();
        assertEquals(0, jv4.g(host, "missing.game", () -> true, attempted::incrementAndGet));
        AtomicInteger guards = new AtomicInteger();
        // initial check; overlay check; final check before startActivity
        assertEquals(0, jv4.g(host, GAME, () -> guards.incrementAndGet() < 3, attempted::incrementAndGet));
        assertEquals(0, attempted.get());
        assertEquals(0, host.calls);
    }

    @Test public void startActivityExceptionRemainsDistinguishableFromNoDispatch() {
        Host host = host();
        host.throwStart = true;
        AtomicInteger attempted = new AtomicInteger();
        assertEquals(0, jv4.g(host, GAME, () -> true, attempted::incrementAndGet));
        assertEquals(1, attempted.get());
        assertEquals(1, host.calls);
    }

    @Test public void actualStartMarksBoundaryExactlyOnceEvenWithoutPanel() {
        Host host = host();
        AtomicInteger attempted = new AtomicInteger();
        assertEquals(1, jv4.g(host, GAME, () -> true, attempted::incrementAndGet));
        assertEquals(1, attempted.get());
        assertEquals(1, host.calls);
    }
}

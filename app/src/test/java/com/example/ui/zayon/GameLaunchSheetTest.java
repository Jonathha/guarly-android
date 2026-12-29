package com.example.ui.zayon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.GameEntry;
import com.zayon.optimize.core.ZyCore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.shadows.ShadowChoreographer;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 34}, application = Application.class,
        shadows = {GameLaunchSheetTest.Core.class, GameLaunchSheetTest.Launch.class, CloudResourceFixture.ShadowRuntime.class})
public class GameLaunchSheetTest {
    // Keep native billing and external activities outside the gesture test.
    @Implements(ZyCore.class)
    public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static int[] featureInfo(int feature) { return new int[]{0}; }
        @Implementation protected static boolean featurePaid(int feature) { return false; }
    }

    @Implements(GameLaunchAction.class)
    public static class Launch {
        @RealObject private GameLaunchAction task;

        @Implementation
        protected void run() {
            launches.add(task);
            task.sheet.d();
        }
    }

    private static final List<GameLaunchAction> launches = new ArrayList<>();
    private final GameEntry game = new GameEntry("test.game", "Game", "0 min", true);
    private ActivityController<Activity> activity;
    private GameLaunchSheet sheet;
    private long downTime;

    @Before
    public void open() {
        launches.clear();
        activity = Robolectric.buildActivity(Activity.class).setup();
        sheet = new GameLaunchSheet(activity.get());
        assertSame(activity.get(), sheet.launchActivity());
        activity.get().setContentView(sheet);
        sheet.g0.put(game.a, new Bitmap[2]); // Skip the asynchronous poster lookup.
        sheet.show(game);
        advance(600);
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(15));
    }

    @After
    public void close() {
        activity.close();
        launches.clear();
    }

    private void advance(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private void touch(int action) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) downTime = now;
        float x = action == MotionEvent.ACTION_MOVE ? -1f : sheet.D.getWidth() / 2f;
        MotionEvent event = MotionEvent.obtain(downTime, now, action, x, 10f, 0);
        try {
            assertTrue(sheet.D.dispatchTouchEvent(event));
        } finally {
            event.recycle();
        }
    }

    @Test
    public void posterCacheKeepsOnlyTwoMostRecentlyUsedGames() {
        sheet.g0.put("second", new Bitmap[2]);
        sheet.g0.get(game.a);
        sheet.g0.put("third", new Bitmap[2]);
        assertEquals(2, sheet.g0.size());
        assertTrue(sheet.g0.containsKey(game.a));
        assertFalse(sheet.g0.containsKey("second"));
    }

    @Test
    public void closedSheetIgnoresLatePosterEvenWhenReopenedForSamePackage() {
        q40 late = new q40(sheet, game, 1);
        Object original = sheet.g0.get(game.a);
        sheet.b();
        late.accept(new Bitmap[2]);
        assertSame(original, sheet.g0.get(game.a));
        GameEntry next = new GameEntry(game.a, "Game", "1 min", true);
        sheet.show(next);
        late.accept(new Bitmap[2]);
        assertSame(original, sheet.g0.get(game.a));
        Bitmap[] fresh = new Bitmap[2];
        new q40(sheet, next, 1).accept(fresh);
        assertSame(fresh, sheet.g0.get(game.a));
    }

    @Test
    public void reopeningWithIdenticalEntryRejectsPreviousGeneration() {
        q40 late = new q40(sheet, game, 1);
        Object original = sheet.g0.get(game.a);
        sheet.b();
        sheet.show(game);
        late.accept(new Bitmap[2]);
        assertSame(original, sheet.g0.get(game.a));
        Bitmap[] fresh = new Bitmap[2];
        new q40(sheet, game, 1).accept(fresh);
        assertSame(fresh, sheet.g0.get(game.a));
    }

    @Test
    public void progressTracksPressAndLaunchesSelectedGameOnce() {
        touch(MotionEvent.ACTION_DOWN);
        advance(450);
        assertEquals(0.5f, sheet.D.getFill(), 0.001f);
        assertEquals("50%", sheet.u.getText().toString());
        assertEquals(sheet.getContext().getText(R.string.gl_mm_keep_holding), sheet.s.getText());
        sheet.D.draw(new Canvas(Bitmap.createBitmap(
                sheet.D.getWidth(), sheet.D.getHeight(), Bitmap.Config.ARGB_8888)));
        advance(450);
        assertEquals("100%", sheet.u.getText().toString());
        assertEquals(sheet.getContext().getText(R.string.gl_mm_launching), sheet.s.getText());
        touch(MotionEvent.ACTION_UP);
        touch(MotionEvent.ACTION_DOWN);
        advance(1800);
        assertEquals(1, launches.size());
        assertEquals(game, launches.get(0).entry);
        assertTrue(launches.get(0).viaGameSpace);
    }

    @Test
    public void waitingForSessionResumesOnceAndCanBeCancelled() {
        sheet.setLaunchEnabled(false);
        touch(MotionEvent.ACTION_DOWN);
        advance(3000);
        assertTrue(sheet.M);
        assertEquals(sheet.getContext().getText(R.string.gs_checking_token), sheet.s.getText());
        assertTrue(launches.isEmpty());
        sheet.b();
        sheet.setLaunchEnabled(true);
        advance(600);
        assertTrue(launches.isEmpty());
        sheet.show(game);
        sheet.setLaunchEnabled(false);
        advance(600);
        touch(MotionEvent.ACTION_DOWN);
        advance(1000);
        sheet.setLaunchEnabled(true);
        sheet.setLaunchEnabled(true);
        advance(100);
        assertEquals(1, launches.size());
    }

    @Test
    public void directLaunchAcceptsReleaseAtDeadlineBetweenFrames() {
        sheet.findViewById(R.id.lm_seg_d).performClick();
        touch(MotionEvent.ACTION_DOWN);
        advance(899);
        advance(1);
        touch(MotionEvent.ACTION_UP);
        assertEquals("100%", sheet.u.getText().toString());
        advance(850);
        assertEquals(1, launches.size());
        assertFalse(launches.get(0).viaGameSpace);
    }

    @Test
    public void earlyReleaseAndImmediateRetryStartFromZero() {
        touch(MotionEvent.ACTION_DOWN);
        advance(899);
        assertEquals("99%", sheet.u.getText().toString());
        touch(MotionEvent.ACTION_UP);
        touch(MotionEvent.ACTION_DOWN);
        assertEquals(0f, sheet.D.getFill(), 0f);
        assertEquals("0%", sheet.u.getText().toString());
        advance(450);
        touch(MotionEvent.ACTION_MOVE);
        advance(2000);
        assertEquals("", sheet.u.getText().toString());
        assertTrue(launches.isEmpty());
    }

    @Test
    public void interruptedGestureAndHiddenWindowNeverLaunch() {
        touch(MotionEvent.ACTION_DOWN);
        advance(450);
        touch(MotionEvent.ACTION_CANCEL);
        advance(1800);
        touch(MotionEvent.ACTION_DOWN);
        advance(450);
        sheet.onWindowFocusChanged(false);
        advance(1800);
        sheet.onWindowFocusChanged(true);
        touch(MotionEvent.ACTION_DOWN);
        advance(900);
        assertEquals("100%", sheet.u.getText().toString());
        sheet.onWindowVisibilityChanged(View.INVISIBLE);
        advance(1800);
        assertTrue(launches.isEmpty());
    }
}

package com.example.ui.zayon

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import com.example.R
import com.example.license.GameSpaceSession
import com.example.license.LicenseClient
import com.example.ui.zayon.gamespace.GameEntry
import com.example.ui.zayon.gamespace.GameSpaceActivity
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 34], application = Application::class, shadows = [GameLaunchSheetTest.Core::class, GameSpaceRestartFlowTest.Feature::class])
class GameSpaceEntryTest {
    private fun confirm() {
        GameSpaceSession.set(LicenseClient.GrantDeadline(
            System.currentTimeMillis() + 60_000, SystemClock.elapsedRealtime() + 60_000))
    }

    @Before fun prepareCloudPolicyFixture() {
        ShadowToast.reset()
        // This suite shares the explicit presentation shadow, not the
        // RestartFlowTest setup that normally supplies its mandatory policy.
        GameSpaceRestartFlowTest.Feature.policy = GameSpaceRestartFlowTest.FixturePolicy()
    }

    @After fun clear() {
        GameSpaceRestartFlowTest.Feature.policy = null
        GameSpaceSession.set(null)
        ShadowSettings.setCanDrawOverlays(false)
    }

    private fun hold(activity: Activity): GameLaunchSheet {
        val sheet = GameLaunchSheet(activity)
        activity.setContentView(sheet)
        val entry = GameEntry("test.game", "Test", "0 min", true)
        sheet.g0[entry.a] = arrayOfNulls<Bitmap>(2)
        sheet.show(entry)
        val down = SystemClock.uptimeMillis()
        val button = sheet.D
        button.layout(0, 0, 200, 100)
        listOf(0L, 900L).forEachIndexed { action, delay ->
            val event = android.view.MotionEvent.obtain(down, down + delay, action, 20f, 20f, 0)
            button.dispatchTouchEvent(event)
            event.recycle()
        }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        return sheet
    }

    @Test fun unconfirmedHoldKeepsSelectorOpen() {
        Robolectric.buildActivity(Activity::class.java).setup().use { host ->
            val sheet = hold(host.get())
            assertTrue(sheet.M)
            assertFalse(sheet.N)
            assertNull(shadowOf(host.get()).nextStartedActivity)
            assertEquals(host.get().getString(R.string.gs_session_unconfirmed), ShadowToast.getTextOfLatestToast())
        }
    }

    @Test fun permissionFailureDoesNotConsumeSelection() {
        confirm()
        ShadowSettings.setCanDrawOverlays(false)
        Robolectric.buildActivity(Activity::class.java).setup().use { host ->
            GameSpaceActivity.open(host.get(), "test.game") { fail("Premature dismissal") }
            assertEquals(host.get().getString(R.string.gs_overlay_required), ShadowToast.getTextOfLatestToast())
        }
    }

    @Test fun sessionLostDuringTransitionDoesNotDismissSelector() {
        confirm()
        ShadowSettings.setCanDrawOverlays(true)
        Robolectric.buildActivity(Activity::class.java).setup().use { host ->
            GameSpaceActivity.open(host.get(), "test.game") { fail("Premature dismissal") }
            val intent = shadowOf(host.get()).nextStartedActivity
            GameSpaceSession.set(null)
            Robolectric.buildActivity(GameSpaceActivity::class.java, intent).create().use { screen ->
                assertTrue(screen.get().isFinishing)
                assertEquals(screen.get().getString(R.string.gs_session_unconfirmed), ShadowToast.getTextOfLatestToast())
                assertEquals(1, ShadowToast.shownToastCount())
            }
        }
    }

    @Test fun confirmedEntryTargetsGameSpaceOnly() {
        confirm()
        ShadowSettings.setCanDrawOverlays(true)
        Robolectric.buildActivity(Activity::class.java).setup().use { host ->
            val sheet = hold(host.get())
            assertTrue(sheet.M)
            val intent = shadowOf(host.get()).nextStartedActivity
            assertEquals(GameSpaceActivity::class.java.name, intent.component?.className)
            assertEquals("test.game", intent.getStringExtra("com.zayon.optimize.GAME_ID"))
            assertNull(shadowOf(host.get()).nextStartedActivity)
            Robolectric.buildActivity(GameSpaceActivity::class.java, intent).create().start().resume().use { screen ->
                // The host test uses an explicit presentation fixture, not the
                // real module rendering. The source sheet must remain until the
                // destination's attached root has an actual layout/preDraw.
                assertTrue(sheet.M)
                screen.visible()
                val content = screen.get().findViewById<android.view.View>(android.R.id.content)
                content.measure(android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY))
                content.layout(0, 0, 800, 600)
                content.viewTreeObserver.dispatchOnPreDraw()
                shadowOf(android.os.Looper.getMainLooper()).idle()
                org.robolectric.shadows.ShadowLog.getLogsForTag("Guarly")
                    .lastOrNull { it.throwable != null }?.throwable?.let { throw it }
                assertFalse(screen.get().isFinishing)
                assertFalse(sheet.M)
                assertSame(screen.get(), GameSpaceRestartFlowTest.Feature.latest.host)
                assertEquals(0, ShadowToast.shownToastCount())
            }
        }
    }
}

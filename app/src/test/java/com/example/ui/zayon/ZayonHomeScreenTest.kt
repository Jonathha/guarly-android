package com.example.ui.zayon

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import com.example.cloud.features.LocalCloudResourceContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.guarly.cloud.resources.R
import com.example.data.games.GameLibrary
import com.example.ui.zayon.gamespace.GameEntry
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = Application::class,
    shadows = [GameLaunchSheetTest.Core::class, ZayonHomeScreenTest.Launch::class, CloudResourceFixture.ShadowRuntime::class]
)
class ZayonHomeScreenTest {
    @Implements(GameLaunchAction::class)
    class Launch {
        @RealObject lateinit var task: GameLaunchAction

        @Implementation
        protected fun run() {
            launches.add(task)
            task.sheet.d()
        }
    }

    companion object {
        private val launches = mutableListOf<GameLaunchAction>()
    }

    @get:Rule val compose = createComposeRule()

    @Test
    fun walletRefreshFollowsCurrentAccessWithoutReplacingHome() {
        val library = GameLibrary(ApplicationProvider.getApplicationContext<Context>())
        val access = mutableStateOf(false)
        var refreshes = 0
        var home: View? = null
        compose.setContent {
            CompositionLocalProvider(LocalCloudResourceContext provides CloudResourceFixture.resourceContext(LocalContext.current)) {
                ZayonHomeScreen(
                    gameLibrary = library,
                    gamesRefreshKey = 0,
                    onGamesChanged = {},
                    gameFeaturesReady = false,
                    accessConfirmed = access.value,
                    onRefreshCredits = { refreshes++ },
                    onContentViewReady = { home = it }
                )
            }
        }
        compose.waitUntil(5000) { home != null }
        val original = requireNotNull(home)
        val refresh = original.findViewById<View>(R.id.home_token_add)
        assertNotNull(refresh)
        compose.runOnIdle {
            refresh.performClick()
            assertEquals(0, refreshes)
            access.value = true
        }
        compose.runOnIdle {
            assertSame(original, home)
            refresh.performClick()
            assertEquals(1, refreshes)
            access.value = false
        }
        compose.runOnIdle {
            assertSame(original, home)
            refresh.performClick()
            assertEquals(1, refreshes)
            access.value = true
        }
        compose.runOnIdle {
            assertSame(original, home)
            refresh.performClick()
            assertEquals(2, refreshes)
        }
    }

    @Test
    fun libraryReusesRowsAndLaunchesOnlyAfterConfirmation() {
        launches.clear()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = GameLibrary(context)
        val prefs = context.getSharedPreferences("ff_game_library", Context.MODE_PRIVATE)
        val revision = mutableIntStateOf(0)
        val confirmed = mutableStateOf(false)
        lateinit var home: View
        try {
            compose.setContent {
                CompositionLocalProvider(LocalCloudResourceContext provides CloudResourceFixture.resourceContext(LocalContext.current)) {
                val allowed = confirmed.value
                ZayonHomeScreen(
                    gameLibrary = library,
                    gamesRefreshKey = revision.intValue,
                    onGamesChanged = { revision.intValue++ },
                    gameFeaturesReady = allowed,
                    accessConfirmed = allowed,
                    onRefreshCredits = {},
                    onContentViewReady = { home = it }
                )
                }
            }
            val empty = home.findViewById<View>(R.id.home_empty)
            val list = home.findViewById<LinearLayout>(R.id.home_rest_list)
            val title = home.findViewById<TextView>(R.id.hero_name)
            val heroMain = home.findViewById<View>(R.id.hero_main)
            compose.waitUntil(5000) { compose.waitForIdle(); empty.visibility == View.VISIBLE }

            prefs.edit().putString("lib", "test.one,test.two,test.three").putString("hero", "missing").apply()
            revision.intValue++
            compose.waitUntil(5000) { compose.waitForIdle(); list.childCount == 3 }
            assertEquals("test.three", title.text.toString())
            assertEquals(View.GONE, empty.visibility)

            val first = list.getChildAt(0)
            assertEquals("test.two", first.findViewById<TextView>(R.id.row_name).text.toString())
            compose.runOnIdle { first.performClick() }
            compose.waitUntil(5000) { compose.waitForIdle(); title.text.toString() == "test.two" }
            assertNull(home.rootView.findViewById<View>(R.id.lm_hold))
            assertTrue(launches.isEmpty())

            prefs.edit().putString("lib", "test.one,test.two").apply()
            revision.intValue++
            compose.waitUntil(5000) { compose.waitForIdle(); list.childCount == 1 }
            assertSame(first, list.getChildAt(0))
            assertEquals("test.one", first.findViewById<TextView>(R.id.row_name).text.toString())

            compose.runOnIdle { first.performClick() }
            compose.waitUntil(5000) { compose.waitForIdle(); title.text.toString() == "test.one" }
            assertNull(home.rootView.findViewById<View>(R.id.lm_hold))
            assertTrue(launches.isEmpty())

            compose.runOnIdle { heroMain.performClick() }
            compose.waitUntil(5000) {
                compose.waitForIdle()
                home.rootView.findViewById<View>(R.id.lm_hold)?.let { it.isShown && it.width > 0 && it.height > 0 } == true
            }
            val hold = home.rootView.findViewById<View>(R.id.lm_hold)
            assertNotNull(hold)
            assertEquals("test.one", home.rootView.findViewById<TextView>(R.id.lm_name).text.toString())
            assertTrue(hold.isShown)
            assertTrue(hold.isEnabled)

            compose.runOnIdle { home.rootView.findViewById<View>(R.id.lm_seg_d).performClick() }
            assertFalse(hold.isEnabled)
            compose.runOnIdle { home.rootView.findViewById<View>(R.id.lm_seg_gs).performClick() }
            assertTrue(hold.isEnabled)

            val wasPaused = ShadowChoreographer.isPaused()
            val prevDelay = ShadowChoreographer.getFrameDelay()
            fun advance(ms: Long) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
            }
            var downTime = 0L
            fun touch(target: View, action: Int) {
                val now = SystemClock.uptimeMillis()
                if (action == MotionEvent.ACTION_DOWN) downTime = now
                val event = MotionEvent.obtain(downTime, now, action, target.width / 2f, target.height / 2f, 0)
                try {
                    assertTrue(target.dispatchTouchEvent(event))
                } finally {
                    event.recycle()
                }
            }

            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(15))
            try {
                touch(hold, MotionEvent.ACTION_DOWN)
                advance(450)
                home.rootView.findViewById<View>(R.id.lm_handle).performClick()
            } finally {
                ShadowChoreographer.setPaused(wasPaused)
                ShadowChoreographer.setFrameDelay(prevDelay)
            }
            compose.waitUntil(5000) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
                compose.waitForIdle()
                !hold.isShown
            }
            assertFalse(hold.isShown)
            assertTrue(launches.isEmpty())

            confirmed.value = true
            compose.runOnIdle { heroMain.performClick() }
            compose.waitUntil(5000) {
                compose.waitForIdle()
                hold.isShown && hold.width > 0 && hold.height > 0 && hold.isEnabled
            }
            assertEquals("test.one", home.rootView.findViewById<TextView>(R.id.lm_name).text.toString())
            assertTrue(hold.isShown)
            assertTrue(hold.isEnabled)

            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(15))
            try {
                touch(hold, MotionEvent.ACTION_DOWN)
                advance(899)
                touch(hold, MotionEvent.ACTION_UP)
                advance(1000)
                assertTrue(launches.isEmpty())

                touch(hold, MotionEvent.ACTION_DOWN)
                advance(900)
                touch(hold, MotionEvent.ACTION_UP)
                touch(hold, MotionEvent.ACTION_DOWN)
                advance(1800)
                touch(hold, MotionEvent.ACTION_UP)
                assertEquals(1, launches.size)
                assertEquals("test.one", launches[0].entry.a)
                assertTrue(launches[0].viaGameSpace)
            } finally {
                ShadowChoreographer.setPaused(wasPaused)
                ShadowChoreographer.setFrameDelay(prevDelay)
            }
        } finally {
            launches.clear()
        }
    }

    @Test
    fun gameSpacePickerOpensOnceWhileConfirmationIsPending() {
        val library = GameLibrary(ApplicationProvider.getApplicationContext<Context>())
        val confirmed = mutableStateOf(false)
        var openings = 0
        lateinit var home: View
        compose.setContent {
            CompositionLocalProvider(LocalCloudResourceContext provides CloudResourceFixture.resourceContext(LocalContext.current)) {
            ZayonHomeScreen(
                gameLibrary = library,
                gamesRefreshKey = 0,
                onGamesChanged = {},
                gameFeaturesReady = confirmed.value,
                accessConfirmed = confirmed.value,
                onGamePickerVisibilityChanged = { if (it) openings++ },
                onRefreshCredits = {},
                onContentViewReady = { home = it }
            )
            }
        }
        compose.runOnIdle {
            repeat(2) { home.findViewById<View>(R.id.home_gs_card).performClick() }
        }
        compose.waitUntil(5000) { compose.waitForIdle(); openings == 1 }
        compose.runOnIdle {
            assertEquals(1, openings)
            confirmed.value = true
        }
        compose.runOnIdle { assertEquals(1, openings) }
    }

    @Test
    @Config(sdk = [24, 34])
    fun recycledIconClearsPreviousBitmapAndShadow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val item = View.inflate(CloudResourceFixture.resourceContext(context), R.layout.item_home_game, null)
        val icon = item.findViewById<GameIconView>(R.id.row_icon)
        icon.layout(0, 0, 80, 80)
        icon.b(Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888), 0)
        icon.b(null, 0)
        assertNull(icon.l)
        assertNull(icon.q.shader)
        assertNull(icon.n)
    }
}

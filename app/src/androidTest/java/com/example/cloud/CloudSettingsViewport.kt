package com.example.cloud

import android.app.UiAutomation
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import com.example.MainActivity
import org.junit.Assert.assertTrue

/** Proof of native settings card geometry and scrolling reachability. */
internal class CloudSettingsViewport(
    private val scenario: ActivityScenario<MainActivity>,
    private val automation: UiAutomation,
    private val navigation: CloudNavigationProbe,
    private val settingsText: (String) -> String,
    private val screenshot: (String) -> Unit,
    private val centeredSettings: Boolean
) {
    fun assertSettingsGeometry(titleName: String) {
        if (!centeredSettings) return
        val title = settingsText(titleName)
        val card = navigation.awaitNode("Settings scroll card: $title") { root ->
            navigation.descendants(root).filter { node ->
                node.className?.toString() == "android.widget.ScrollView" &&
                    navigation.descendants(node).any { it.text?.toString() == title }
            }
        }
        val bounds = android.graphics.Rect()
        card.getBoundsInScreen(bounds)
        var safeArea = android.graphics.Rect()
        var density = 1f
        scenario.onActivity { activity ->
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay.getRealMetrics(metrics)
            density = metrics.density
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout())
                ?: androidx.core.graphics.Insets.NONE
            safeArea = android.graphics.Rect(insets.left, insets.top,
                metrics.widthPixels - insets.right, metrics.heightPixels - insets.bottom)
        }
        CloudRenderChecks.centeredCard(title, bounds, safeArea, density)
    }
    fun settingsCardBounds(titleName: String): android.graphics.Rect {
        val title = settingsText(titleName)
        val node = navigation.awaitNode("Settings scroll card: $title") { root ->
            navigation.descendants(root).filter { candidate ->
                candidate.className?.toString() == "android.widget.ScrollView" &&
                    navigation.descendants(candidate).any { it.text?.toString() == title }
            }
        }
        return android.graphics.Rect().also(node::getBoundsInScreen)
    }
    fun swipeSettingsUp(card: android.graphics.Rect) {
        val x = card.exactCenterX()
        val startY = card.top + card.height() * .83f
        val endY = card.top + card.height() * .22f
        val start = SystemClock.uptimeMillis()
        fun inject(action: Int, y: Float) {
            val event = android.view.MotionEvent.obtain(start, SystemClock.uptimeMillis(),
                action, x, y, 0)
            try {
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                assertTrue("Settings swipe injection failed", automation.injectInputEvent(event, true))
            } finally { event.recycle() }
        }
        inject(android.view.MotionEvent.ACTION_DOWN, startY)
        for (i in 1..8) {
            SystemClock.sleep(40)
            inject(android.view.MotionEvent.ACTION_MOVE, startY + (endY - startY) * i / 8f)
        }
        inject(android.view.MotionEvent.ACTION_UP, endY)
        SystemClock.sleep(350)
    }
    fun showLastLanguage() {
        val card = settingsCardBounds("st_language")
        fun lastLanguageVisible(): Boolean {
            val roots = listOfNotNull(automation.rootInActiveWindow) + automation.windows.mapNotNull { it.root }
            return roots.any { root ->
                navigation.descendants(root).any { node ->
                    if (!navigation.visible(node) || node.text?.toString() != "简体中文") false
                    else {
                        val bounds = android.graphics.Rect()
                        node.getBoundsInScreen(bounds)
                        // The entire option is reachable inside the rounded
                        // native scroll container, not merely a clipped label.
                        bounds.top > card.top && bounds.bottom < card.bottom &&
                            bounds.left >= card.left && bounds.right <= card.right
                    }
                }
            }
        }
        var swipes = 0
        while (!lastLanguageVisible() && swipes < 6) {
            swipeSettingsUp(card)
            swipes++
        }
        assertTrue("Last language option not reachable by native scrolling", lastLanguageVisible())
        Log.i("GuarlyCloudProof", "Last language option visible after $swipes swipe(s)")
        screenshot("-settings-lang-last")
    }
}

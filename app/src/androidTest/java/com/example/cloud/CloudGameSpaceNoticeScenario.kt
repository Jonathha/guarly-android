package com.example.cloud

import android.app.Instrumentation
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.test.core.app.ActivityScenario
import com.example.ui.zayon.gamespace.GameSpaceActivity
import org.junit.Assert.*

/** Verifies the launch notice in the already-established render-only Activity. */
internal object CloudGameSpaceNoticeScenario {
    fun verify(
        scenario: ActivityScenario<GameSpaceActivity>,
        instrumentation: Instrumentation,
        app: Context,
        fixture: String,
        id: (String) -> Int,
        ensureUnobstructedScreenshot: () -> Unit
    ) {
        // Render the actual Guarly in-app launch field without an admission,
        // network request, external game or overlay permission.
        fun assertLaunchField(activity: com.example.ui.zayon.gamespace.GameSpaceActivity, text: String) {
            val slot = requireNotNull(activity.findViewById<android.view.ViewGroup>(id("gs_toast")))
            CloudRenderChecks.launchField(slot, text)
        }
        scenario.onActivity { it.showLaunchProgress() }
        SystemClock.sleep(2400L) // beyond the previous generic 1800-ms hide timer
        instrumentation.waitForIdleSync()
        scenario.onActivity { assertLaunchField(it, "Confirmando...") }
        ensureUnobstructedScreenshot()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        CloudRenderScreenshots.write(screenshot, app.filesDir, fixture, "-gs-confirming")
        screenshot.recycle()
        scenario.onActivity { activity ->
            activity.showLaunchIssue("Falha de teste")
            activity.clearLaunchProgress() // billing finally must not erase its own terminal message
            assertLaunchField(activity, "Falha de teste")
            activity.showLaunchProgress()
            activity.clearLaunchProgress() // canceled attempt begins fade
            activity.showLaunchProgress() // a new attempt immediately reuses the single slot
        }
        SystemClock.sleep(450L)
        instrumentation.waitForIdleSync()
        scenario.onActivity { activity ->
            assertLaunchField(activity, "Confirmando...")
            activity.showRestartChoice("test.game")
            val slot = requireNotNull(activity.findViewById<View>(id("gs_toast")))
            assertEquals(View.GONE, slot.visibility)
            val restart = requireNotNull(activity.findViewById<View>(id("rs_scrim")))
            assertTrue(restart.isShown && restart.performClick())
        }
        Log.i("GuarlyCloudProof", "Actual Guarly launch notice: exact recorded appearance, persistent confirmation, stale fade rejected, restart choice intact")
    }
}

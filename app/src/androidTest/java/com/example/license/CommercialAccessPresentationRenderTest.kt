package com.example.license

import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.basepatch.BasePatchCoordinator
import com.example.basepatch.BasePatchEntry
import com.example.basepatch.BasePatchInstallation
import com.example.basepatch.BasePatchManifest
import com.example.basepatch.BasePatchSlots
import com.example.basepatch.BasePatchStore
import com.example.basepatch.StartupPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Exercises the real CommercialAccessScreen Compose → AndroidView → native
 * renderer and its process-pinned startup-presentation consumer. Optional
 * signed artifact fixture must be supplied before process start, just as the
 * existing StartupPresentationRenderTest; run baseline and patch separately.
 * No account, KEY, Nuvem authentication or outbound Discord is simulated.
 */
@RunWith(AndroidJUnit4::class)
class CommercialAccessPresentationRenderTest {
    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
        }
    }

    @Test fun verifiedStartupPresentationReachesActualNativeScreen() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val args = InstrumentationRegistry.getArguments()
        val patched = args.getString("commercialPresentationFixture") == "true"
        val expectedCardRadius = args.getString("commercialPresentationCardRadiusDp")?.toInt()
        val expectedButtonRadius = args.getString("commercialPresentationButtonRadiusDp")?.toInt()
        if (patched) {
            require(expectedCardRadius != null || expectedButtonRadius != null)
            val input = File(app.filesDir, "basepatch-render-fixture")
            val installation = BasePatchInstallation.read(app)
            val manifest = BasePatchManifest.verify(File(input, "manifest.token").readText().trim(), installation)
            val changed = manifest.applicable.filter(BasePatchEntry::changed)
            assertEquals(listOf(BasePatchSlots.STARTUP_PRESENTATION), changed.map { it.id })
            val store = BasePatchStore.forInstallation(app, installation)
            store.beginTransfer(manifest)
            val entry = changed.single()
            if (!store.valid(entry)) {
                File(input, "objects/${entry.sha256}").copyTo(store.partialFile(entry), overwrite = true)
                store.commitObject(entry)
            }
            store.stageVerified(manifest)
        }
        BasePatchCoordinator.prepareCached(app)
        val pinned = StartupPresentation.current(app)
        if (expectedCardRadius != null) assertEquals(expectedCardRadius, pinned.accessCardRadiusDp)
        if (expectedButtonRadius != null) assertEquals(expectedButtonRadius, pinned.accessButtonRadiusDp)

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.enableEdgeToEdge()
                activity.setContent {
                    CommercialAccessScreen(CommercialAccessView.Reason.TRIAL_EXHAUSTED, darkTheme = true)
                }
            }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(650)
            instrumentation.waitForIdleSync()

            scenario.onActivity { activity ->
                val actual = descendants(activity.window.decorView).filterIsInstance<CommercialAccessView>().single()
                val cards = descendants(actual).filter { child ->
                    child.isClickable && child.contentDescription?.toString()?.let {
                        it.startsWith("Start, ") || it.startsWith("Plus, ") ||
                            it.startsWith("Pro, ") || it.startsWith("Ultra, ")
                    } == true
                }.toList()
                assertEquals(4, cards.size)
                val selectedCard = cards.single { it.isSelected }
                val radius = ((selectedCard.background as RippleDrawable).getDrawable(0) as GradientDrawable).cornerRadius
                val density = actual.resources.displayMetrics.density
                assertEquals((pinned.accessCardRadiusDp * density + .5f).toInt().toFloat(), radius, 0.1f)
                val action = descendants(actual).single {
                    it.isClickable && it.contentDescription?.toString() == actual.context.getString(com.example.R.string.commercial_access_discord)
                }
                val actionRadius = ((action.background as RippleDrawable).getDrawable(0) as GradientDrawable).cornerRadius
                assertEquals((pinned.accessButtonRadiusDp * density + .5f).toInt().toFloat(), actionRadius, 0.1f)
                assertTrue(action.height >= (pinned.accessButtonHeightDp * density + .5f).toInt())
                val last = cards.single { it.contentDescription.toString().startsWith("Ultra, ") }
                assertTrue(last.performClick())
                assertEquals(3, actual.getSelectedPlanIndex())
            }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(350)
            if (args.getString("diagnosticCapture") == "true") {
                val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                val dir = File(app.cacheDir, "commercial-access-proof").apply { mkdirs() }
                File(dir, if (patched) "presentation-patched.png" else "presentation-embedded.png")
                    .outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                bitmap.recycle()
            }
        }
    }
}

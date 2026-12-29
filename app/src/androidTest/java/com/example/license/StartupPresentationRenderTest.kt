package com.example.license

import android.graphics.Bitmap
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.basepatch.BasePatchCoordinator
import com.example.basepatch.BasePatchEntry
import com.example.basepatch.BasePatchInstallation
import com.example.basepatch.BasePatchManifest
import com.example.basepatch.BasePatchSlots
import com.example.basepatch.BasePatchStore
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Same host APK, same real Compose renderer, and independently signed
 * presentation-only artifact. Run baseline/fixture in separate processes.
 * No license, installation permission or network request is simulated. */
@RunWith(AndroidJUnit4::class)
class StartupPresentationRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun realUpdateNoticeUsesSelectedPresentation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val args = InstrumentationRegistry.getArguments()
        val patched = args.getString("startupPresentationFixture") == "true"
        val expectedWidth = args.getString("startupPresentationWidthDp")?.toInt()
        if (patched) {
            requireNotNull(expectedWidth)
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

        var clicked = false
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                val state = remember { UpdateState() }
                UpdateNotice(state, retry = { clicked = true })
            }
        }
        compose.onNodeWithText("Atualize o Guarly").assertIsDisplayed()
        compose.onNodeWithText("Não foi possível consultar as atualizações.").assertIsDisplayed()
        val action = compose.onNodeWithText("Consultar novamente").assertIsDisplayed()
        // The existing merged TextButton fills the real width-constrained
        // update layout. A/B needs a viewport wider than both test widths
        // plus the unchanged 48dp horizontal padding (e.g. landscape/tablet).
        val widthDp = action.fetchSemanticsNode().boundsInRoot.width / app.resources.displayMetrics.density
        if (expectedWidth != null) {
            assertEquals("Verified artifact must reach the actual renderer", expectedWidth.toFloat(), widthDp, 1.5f)
        } else {
            assertTrue("Baseline retry button must fit its existing width", widthDp in 48f..421.5f)
        }
        action.performClick()
        compose.runOnIdle { assertTrue("Retry action must remain installed and functional", clicked) }
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val dir = File(app.cacheDir, "basepatch-render-proof").apply { mkdirs() }
        File(dir, if (patched) "startup-presentation-patched.png" else "startup-presentation-embedded.png")
            .outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}

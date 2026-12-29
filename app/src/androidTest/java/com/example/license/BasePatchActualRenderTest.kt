package com.example.license

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.R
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
import kotlin.math.abs

/** Run on a freshly installed isolated test APK. Optional fixture mode uses
 * the real signed manifest verifier and private immutable object store with a
 * separately prepared synthetic signing identity; it never authorizes a KEY. */
@RunWith(AndroidJUnit4::class)
class BasePatchActualRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rendersActualNativeKeyAndOriginalUpdateNotice() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val args = InstrumentationRegistry.getArguments()
        val patched = args.getString("basePatchFixture") == "true"
        val invalid = args.getString("basePatchInvalidFixture") == "true"
        val recovery = args.getString("basePatchRecovery") == "true"
        require(!invalid || patched)
        require(!recovery || !patched)
        val expected = if (patched) stageSignedFixture(app) else emptyMap()
        if (patched || recovery) BasePatchCoordinator.prepareCached(app)

        // Run invalid-fixture mode on a clean isolated app install, then
        // restart the process (without clearing app data) in recovery mode.
        // Here only a synthetic signature is used; valid ELF/JNI is loaded,
        // but its intentionally truncated draw packet is rejected by the
        // installed probe. LicenseGate reads available=false for Compose.
        if (invalid) {
            var failure: Throwable? = null
            instrumentation.runOnMainSync {
                try {
                    assertFalse("Malformed native packet must reject the renderer", RustKeyUi.available)
                    assertFalse("Failed lazy load cannot retry another .so", RustKeyUi.available)
                    assertNull(NativePatchLoader.loadedKeyUiPatch)
                } catch (error: Throwable) { failure = error }
            }
            failure?.let { throw it }
            val installation = BasePatchInstallation.read(app)
            assertNull("Rejected first generation cannot remain active",
                BasePatchStore.forInstallation(app, installation).advertisedRevision())
            return
        }

        var probeFailure: Throwable? = null
        instrumentation.runOnMainSync {
            try {
                assertTrue("Expected real Rust renderer via installed JNI bridge", RustKeyUi.available)
                if (patched) {
                    assertLoaded(expected.getValue(BasePatchSlots.KEY_UI), NativePatchLoader.loadedKeyUiPatch)
                    // The fixture was compiled from an isolated copy of the same
                    // Rust source with a distinct heading. This packet proves the
                    // patched JNI code ran, not simply that a file was downloaded.
                    val handle = RustKeyUi.nativeCreate()
                    assertNotEquals(0L, handle)
                    try {
                        RustKeyUi.nativeSetState(handle, RustKeyUi.SCENE_KEY, 0, 0, "")
                        var frame: ByteArray? = null
                        repeat(40) { i -> frame = RustKeyUi.nativeFrame(handle, i * 50L, 360f, 780f, 24f) }
                        val marker = args.getString("basePatchFrameMarker") ?: "Ativação patch local"
                        assertTrue("Patched Rust render packet must contain its fixture marker",
                            requireNotNull(frame).toString(Charsets.UTF_8).contains(marker))
                    } finally { RustKeyUi.nativeDestroy(handle) }
                } else assertNull(NativePatchLoader.loadedKeyUiPatch)
            } catch (failure: Throwable) {
                probeFailure = failure
            }
        }
        probeFailure?.let { throw it }

        val showUpdateNotice = mutableStateOf(false)
        var keyView: RustKeyView? = null
        val dark = intArrayOf(
            0xff0b0d12.toInt(), 0xfff4f6f9.toInt(), 0xff8e95a5.toInt(), 0xffff5e00.toInt(),
            0xffffffff.toInt(), 0xffff5252.toInt(), 0xff222734.toInt(), 0xff181c26.toInt()
        )
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                if (showUpdateNotice.value) {
                    val state = remember { UpdateState() }
                    UpdateNotice(state) { }
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            RustKeyView(context).also { view ->
                                keyView = view
                                view.bind(RustKeyUi.SCENE_KEY, 0, false, "", dark, "")
                            }
                        }
                    )
                }
            }
        }
        val deadline = SystemClock.elapsedRealtime() + 15_000L
        var visible = false
        while (SystemClock.elapsedRealtime() < deadline && !visible) {
            compose.runOnIdle {
                visible = keyView?.getChildAt(0)?.visibility == View.VISIBLE
            }
            if (!visible) SystemClock.sleep(100)
        }
        assertTrue("Real KEY renderer must expose its editable field", visible)
        capture(app, if (patched) "native-key-patched" else "native-key-embedded")

        compose.runOnIdle { showUpdateNotice.value = true }
        compose.onNodeWithText("Atualize o Guarly").assertIsDisplayed()
        compose.onNodeWithText("Não foi possível consultar as atualizações.").assertIsDisplayed()

        if (patched) {
            val heading = requireNotNull(BasePatchFonts.loadedPatch(BasePatchSlots.HEADING))
            val body = requireNotNull(BasePatchFonts.loadedPatch(BasePatchSlots.BODY))
            assertLoaded(expected.getValue(BasePatchSlots.HEADING), heading)
            assertLoaded(expected.getValue(BasePatchSlots.BODY), body)
            // Fixture slots use different real fonts, so the Android parser
            // must produce metrics distinct from the installed originals.
            fun measure(tf: android.graphics.Typeface): Float =
                Paint().apply { typeface = tf; textSize = 24f }.measureText("Atualize o Guarly")
            assertTrue(abs(measure(BasePatchFonts.loadTypeface(heading)) -
                measure(requireNotNull(ResourcesCompat.getFont(app, R.font.oxanium_bold)))) > 0.1f)
            assertTrue(abs(measure(BasePatchFonts.loadTypeface(body)) -
                measure(requireNotNull(ResourcesCompat.getFont(app, R.font.chakra_petch_semibold)))) > 0.1f)
        } else {
            assertNull(BasePatchFonts.loadedPatch(BasePatchSlots.HEADING))
            assertNull(BasePatchFonts.loadedPatch(BasePatchSlots.BODY))
        }
        capture(app, if (patched) "update-notice-patched" else "update-notice-embedded")
    }

    private fun stageSignedFixture(app: Context): Map<String, BasePatchEntry> {
        val input = File(app.filesDir, "basepatch-render-fixture")
        val installation = BasePatchInstallation.read(app)
        val manifest = BasePatchManifest.verify(File(input, "manifest.token").readText().trim(), installation)
        val expected = manifest.applicable.filter(BasePatchEntry::changed).associateBy { it.id }
        assertTrue(expected.keys.containsAll(setOf(BasePatchSlots.KEY_UI, BasePatchSlots.HEADING, BasePatchSlots.BODY)))
        val store = BasePatchStore.forInstallation(app, installation)
        // No network: the fixture presents the exact signed known head. Its
        // objects follow the same partial → verified → complete stage path.
        store.beginTransfer(manifest)
        expected.values.forEach { entry ->
            if (!store.valid(entry)) {
                File(input, "objects/${entry.sha256}").copyTo(store.partialFile(entry), overwrite = true)
                store.commitObject(entry)
            }
            assertTrue(store.valid(entry))
        }
        store.stageVerified(manifest)
        return expected
    }

    private fun assertLoaded(entry: BasePatchEntry, file: File?) {
        val loaded = requireNotNull(file)
        assertFalse("Executable/data patch must remain immutable", loaded.canWrite())
        val digest = loaded.inputStream().use { BasePatchInstallation.digest(it, entry.sizeBytes) }
        assertEquals(entry.sha256, digest.sha256)
        assertEquals(entry.sizeBytes, digest.bytes)
    }

    private fun capture(context: Context, name: String) {
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val dir = File(context.cacheDir, "basepatch-render-proof").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }
}

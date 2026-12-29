package com.example.license

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Render the actual Rust/JNI/Android Canvas path. Stage facts are fixtures, not server authorization. */
@RunWith(AndroidJUnit4::class)
class RustKeyVerificationScreenTest {
    @Test
    fun verificationRendersBothThemesAndRetainsRealActivationView() {
        assertTrue("Expected the real Rust KEY renderer to load", RustKeyUi.available)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        fun capture(name: String) {
            if (InstrumentationRegistry.getArguments().getString("diagnosticCapture") != "true") return
            val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(app.cacheDir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        // Same production Material palette supplied to RustKeyView in LicenseGate.
        val dark = intArrayOf(
            0xff0b0d12.toInt(), 0xfff4f6f9.toInt(), 0xff8e95a5.toInt(), 0xffff5e00.toInt(),
            0xffffffff.toInt(), 0xffff5252.toInt(), 0xff222734.toInt(), 0xff181c26.toInt()
        )
        val light = intArrayOf(
            0xfff8f9fa.toInt(), 0xff1f1f1f.toInt(), 0xff49454f.toInt(), 0xffff5e00.toInt(),
            0xffffffff.toInt(), 0xffff5252.toInt(), 0xff79747e.toInt(), 0xffe7e0d8.toInt()
        )
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            var view: RustKeyView? = null
            scenario.onActivity { activity ->
                view = RustKeyView(activity).also { keyView ->
                    activity.setContentView(keyView)
                    keyView.bind(RustKeyUi.SCENE_KEY, 0, false, "", dark, "")
                }
            }
            fun waitForState(description: String, predicate: (RustKeyView) -> Boolean) {
                val deadline = SystemClock.elapsedRealtime() + 15_000L
                while (SystemClock.elapsedRealtime() < deadline) {
                    var matches = false
                    scenario.onActivity { matches = predicate(requireNotNull(view)) }
                    if (matches) return
                    SystemClock.sleep(100)
                }
                throw AssertionError("KEY renderer state not reached: $description")
            }
            waitForState("initial editable field") { it.getChildAt(0).visibility == View.VISIBLE }
            scenario.onActivity {
                val keyView = requireNotNull(view)
                assertEquals(View.VISIBLE, keyView.getChildAt(0).visibility)
                keyView.bind(RustKeyUi.SCENE_VERIFY, 2, false, "", dark, "")
            }
            waitForState("verification owns the screen") { it.getChildAt(0).visibility == View.INVISIBLE }
            SystemClock.sleep(700) // capture after the progress easing, not a transient frame
            scenario.onActivity { activity ->
                val keyView = requireNotNull(view)
                assertTrue(keyView.width > 0 && keyView.height > 0)
                assertEquals(activity.getString(R.string.integrity_verification_stage, 3, RustKeyUi.STEP_COUNT),
                    keyView.contentDescription.toString())
                assertEquals(View.INVISIBLE, keyView.getChildAt(0).visibility)
                assertFalse(keyView.getChildAt(1).isEnabled)
            }
            capture("key-verification-dark.png")
            scenario.onActivity {
                requireNotNull(view).bind(RustKeyUi.SCENE_VERIFY, 4, false, "", light, "")
            }
            SystemClock.sleep(950)
            scenario.onActivity { activity ->
                assertEquals(activity.getString(R.string.integrity_verification_stage, 5, RustKeyUi.STEP_COUNT),
                    requireNotNull(view).contentDescription.toString())
            }
            capture("key-verification-light.png")
            scenario.onActivity {
                requireNotNull(view).bind(RustKeyUi.SCENE_VERIFY, RustKeyUi.STEP_COUNT - 1, false, "", light, "")
            }
            waitForState("final validation stage") {
                it.contentDescription == it.context.getString(R.string.integrity_verification_stage,
                    RustKeyUi.STEP_COUNT, RustKeyUi.STEP_COUNT)
            }
            scenario.onActivity {
                val keyView = requireNotNull(view)
                assertEquals(View.INVISIBLE, keyView.getChildAt(0).visibility)
                assertFalse(keyView.getChildAt(1).isEnabled)
            }
            capture("key-verification-final.png")
            scenario.onActivity {
                // A retry or denial returns to the original editable native form.
                requireNotNull(view).bind(RustKeyUi.SCENE_KEY, 0, false, "Chave inválida", light, "")
            }
            waitForState("editable field restored") { it.getChildAt(0).visibility == View.VISIBLE && it.getChildAt(0).isEnabled }
            scenario.onActivity {
                val keyView = requireNotNull(view)
                assertEquals(null, keyView.contentDescription)
                assertEquals(View.VISIBLE, keyView.getChildAt(0).visibility)
                assertTrue(keyView.getChildAt(0).isEnabled)
            }
        }
    }
}

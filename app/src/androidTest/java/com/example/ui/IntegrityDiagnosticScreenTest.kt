package com.example.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.R
import com.example.data.logs.AppLogStore
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/** Exercises the real host Composable and local clipboard. No KEY or cloud data is needed. */
@RunWith(AndroidJUnit4::class)
class IntegrityDiagnosticScreenTest {
    @get:Rule val compose = createComposeRule()

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun localized(dark: Boolean): Context {
        val config = Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("pt-BR"))
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or (
                if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            )
        }
        return app.createConfigurationContext(config)
    }

    private fun verifyContrast(context: Context) {
        val pairs = listOf(
            R.color.zy_text_hi to R.color.zy_bg_0,
            R.color.zy_text_hi to R.color.zy_bg_root,
            R.color.zy_text_soft to R.color.zy_bg_root,
            R.color.zy_on_accent to R.color.zy_accent_fill
        )
        for ((foreground, background) in pairs) {
            val ratio = ColorUtils.calculateContrast(context.getColor(foreground), context.getColor(background))
            assertTrue("Text contrast must be at least 4.5:1; got $ratio", ratio >= 4.5)
        }
    }

    private fun captureIfRequested(fileName: String) {
        if (InstrumentationRegistry.getArguments().getString("diagnosticCapture") != "true") return
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(app.cacheDir, fileName).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun darkScreenShowsReadableActionsAndCopiesRealSanitizedLogs() {
        val context = localized(true)
        verifyContrast(context)
        val message = context.getString(R.string.gs_integrity_failed)
        val marker = "Diagnostic screen clipboard integration"
        AppLogStore.install(app)
        AppLogStore.milestone("diagnostic-ui-test", "$marker key=KEY-A1B2")
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides context.resources.configuration) {
                MyApplicationTheme(darkTheme = true) { IntegrityDiagnosticScreen(message) }
            }
        }
        compose.onNodeWithText(context.getString(R.string.integrity_diagnostic_title)).assertIsDisplayed()
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.startup_copy_logs)).performScrollTo().assertIsDisplayed()
        captureIfRequested("integrity-diagnostic-dark.png")
        compose.onNodeWithText(context.getString(R.string.startup_copy_logs)).performClick()
        val copied = context.getString(R.string.st_logs_copied)
        val truncated = context.getString(R.string.st_logs_copied_truncated)
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasText(copied) or hasText(truncated)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
            val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            assertTrue("Expected actual local diagnostic logs", text.contains(marker))
            assertFalse("Synthetic key must be redacted", text.contains("KEY-A1B2"))
        }
        captureIfRequested("integrity-diagnostic-copied.png")
    }

    @Test
    fun lightScreenKeepsActionsReachableInSmallViewportWithLargeText() {
        val context = localized(false)
        verifyContrast(context)
        var retried = 0
        var closed = 0
        val message = context.getString(R.string.gs_integrity_failed)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides context.resources.configuration,
                LocalDensity provides Density(density.density, fontScale = 1.8f)
            ) {
                MyApplicationTheme(darkTheme = false) {
                    Box(Modifier.size(320.dp, 360.dp)) {
                        IntegrityDiagnosticScreen(message, onRetry = { retried++ }, onClose = { closed++ })
                    }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.integrity_diagnostic_title)).performScrollTo().assertIsDisplayed()
        captureIfRequested("integrity-diagnostic-light-large-text.png")
        compose.onNodeWithText(context.getString(R.string.startup_copy_logs)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.integrity_diagnostic_retry)).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(R.string.startup_close)).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, retried)
            assertEquals(1, closed)
        }
        captureIfRequested("integrity-diagnostic-light-large-actions.png")
    }

    @Test
    fun slowIntegrityWithoutErrorDoesNotOfferLogsOrRetry() {
        val context = localized(false)
        val message = context.getString(R.string.startup_integrity_slow)
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides context.resources.configuration) {
                MyApplicationTheme(darkTheme = false) {
                    IntegrityDiagnosticScreen(message, onClose = {}, showLogs = false)
                }
            }
        }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.startup_copy_logs)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.integrity_diagnostic_retry)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.startup_close)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lightScreenNormalTextAndLongExplanationAreVisible() {
        val context = localized(false)
        verifyContrast(context)
        val message = context.getString(R.string.gs_integrity_failed)
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides context.resources.configuration) {
                MyApplicationTheme(darkTheme = false) {
                    IntegrityDiagnosticScreen(message, onRetry = {}, onClose = {})
                }
            }
        }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.integrity_diagnostic_logs_hint)).performScrollTo().assertIsDisplayed()
        captureIfRequested("integrity-diagnostic-light.png")
    }
}

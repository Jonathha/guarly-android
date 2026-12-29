package com.example.cloud

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import com.example.MainActivity
import org.junit.Assert.*

/** Runs the ordinary Settings walkthrough. True means the settings-only fixture is finished. */
internal object CloudSettingsScenario {
    fun verify(
        args: Bundle,
        app: Context,
        moduleContext: Context,
        instrumentation: Instrumentation,
        scenario: ActivityScenario<MainActivity>,
        automation: UiAutomation,
        navigation: CloudNavigationProbe,
        moduleId: (String, String) -> Int,
        profileProbe: (String, Boolean) -> Unit,
        currentNavigation: () -> String,
        screenshot: (String) -> Unit
    ): Boolean {
        fun settingsText(name: String) = moduleContext.getString(moduleId("string",name))
        val centeredSettings = args.getString("centeredSettings") == "true"
        val settingsOnly = args.getString("settingsOnly") == "true"
        val viewport = CloudSettingsViewport(
            scenario, automation, navigation, ::settingsText, screenshot, centeredSettings
        )
        fun profileControl(description: String, click: Boolean = false) =
            profileProbe(description, click)
        fun systemBack() {
            assertTrue("Android back action failed", automation.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
        }
        fun localSettingsSnapshot(): Map<String, Map<String, *>> =
            listOf("ff_zayon_settings", "zayon_overlay").associateWith {
                app.getSharedPreferences(it, android.content.Context.MODE_PRIVATE).all.toMap()
            }
        val beforeSettings = if (settingsOnly) localSettingsSnapshot() else null
        // The profile gear is now a native programmatic view, not the retired XML ID.
        profileControl("Configurações")
        assertEquals("PROFILE", currentNavigation())
        screenshot("-profile")
        profileControl("Configurações", click = true)
        assertEquals("SETTINGS", currentNavigation())
        SystemClock.sleep(600)
        screenshot("-settings-attempt")
        try {
            navigation.byText(settingsText("st_title"))
        } catch (error: AssertionError) {
            Log.i("GuarlyCloudProof", "Settings timeout, activeWindow=" + automation.rootInActiveWindow?.packageName)
            currentNavigation()
            screenshot("-settings-timeout")
            throw error
        }
        screenshot("-settings")
        viewport.assertSettingsGeometry("st_title")
        if (centeredSettings) {
            val removed = settingsText("st_overlay_color")
            val roots = listOfNotNull(automation.rootInActiveWindow) + automation.windows.mapNotNull { it.root }
            assertFalse("Overlay colour option still visible",
                roots.any { root -> navigation.descendants(root).any { navigation.visible(it) && it.text?.toString() == removed } })
        }
        val close = instrumentation.targetContext.getString(android.R.string.cancel)
        for ((row, subtitle, slot) in listOf(
            Triple("st_language", "st_lang_page_sub", "lang"),
            Triple("st_appearance", "st_theme_page_sub", "theme"),
            Triple("st_logs", "st_logs_page_sub", "logs"))) {
            navigation.tap(navigation.byText(settingsText(row)))
            navigation.byText(settingsText(subtitle))
            screenshot("-settings-$slot")
            viewport.assertSettingsGeometry(row)
            if (slot == "lang" && settingsOnly) {
                viewport.showLastLanguage()
                systemBack()
                navigation.byText(settingsText("st_title"))
                assertEquals("SETTINGS", currentNavigation())
                // Never select any language in this fixture.
                assertEquals(beforeSettings, localSettingsSnapshot())
                continue
            }
            val logsBackId = moduleContext.resources.getIdentifier(
                "st_diag_go_back", "string", "com.example.guarly.cloud.resources"
            )
            if (slot == "logs" && args.getString("diagnosticLogs") == "true") {
                assertTrue("New diagnostics UI must be present in current module", logsBackId != 0)
                val marker = "Cloud settings log clipboard integration"
                com.example.data.logs.AppLogStore.milestone("diagnostic-ui-test", marker)
                navigation.tap(navigation.byDescription(settingsText("st_diag_copy_logs")))
                val results = setOf(
                    moduleContext.getString(com.example.R.string.st_logs_copied),
                    moduleContext.getString(com.example.R.string.st_logs_copied_truncated)
                )
                navigation.awaitNode("Inline log export result") {
                    navigation.descendants(it).filter { n -> n.text?.toString()?.let(results::contains) == true }
                }
                scenario.onActivity { activity ->
                    val clipboard = requireNotNull(activity.getSystemService(android.content.ClipboardManager::class.java))
                    val copied = clipboard.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()
                    assertTrue("Actual log clipboard export missing", copied.contains(marker))
                }
                screenshot("-settings-logs-copied")
                viewport.assertSettingsGeometry("st_logs")
            }
            val backDescription = if (slot == "logs" && logsBackId != 0) moduleContext.getString(logsBackId) else close
            navigation.tap(navigation.byDescription(backDescription))
            navigation.byText(settingsText("st_title"))
        }
        if (settingsOnly) {
            val bounds = viewport.settingsCardBounds("st_title")
            val dp = app.resources.displayMetrics.density
            // Hit the scrim in the margin, not any of the native
            // controls, then prove both outside and system back close.
            navigation.tapAt(bounds.exactCenterX(), (bounds.top - 8f * dp).coerceAtLeast(1f))
            SystemClock.sleep(350)
            assertEquals("PROFILE", currentNavigation())
            profileControl("Configurações", click = true)
            navigation.byText(settingsText("st_title"))
            systemBack()
            SystemClock.sleep(350)
            assertEquals("PROFILE", currentNavigation())
            assertEquals(beforeSettings, localSettingsSnapshot())
            return true
        }
        navigation.tap(navigation.byDescription(close))
        SystemClock.sleep(350)
        return false
    }
}

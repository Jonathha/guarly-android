package com.zayon.optimize.overlay

import android.app.Application
import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import com.example.cloud.ui.CloudOverlaySession
import com.example.license.GameSpaceSession
import com.example.license.LicenseClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.util.ReflectionHelpers
import java.util.function.Consumer

/** Actual host marker storage, with a presentation-only owner fixture. The
 * controller, game launcher, backend process observer and renderer are never
 * invoked by these tests. Neither fixture grant nor marker authorizes access. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TerminalExitMarkerTest {
    private fun owner(): CloudOverlaySession = object : CloudOverlaySession {
        override fun start(attached: Consumer<View>) { error("not a service start test") }
        override fun isVisible() = true
        override fun configurationChanged(configuration: Configuration) = Unit
        override fun close(relaunch: Boolean) { error("no controller is running") }
    }

    @After fun reset() {
        GameSpaceSession.onGrantChanged = null
        GameSpaceSession.set(null)
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test fun hostPersistsTerminalWitnessBeforeCleanupAndCancelsForActualOwner() {
        val service = Robolectric.buildService(OverlayService::class.java).create().get()
        val panel = owner()
        ReflectionHelpers.setField(service,"h",panel)
        ShadowSettings.setCanDrawOverlays(true)
        val prefs=service.getSharedPreferences("overlay_visual_recovery",0)
        val token="opaque-unit-test-fixture"
        service.getSharedPreferences("license_vault",0).edit().putString("signed_grant",token).commit()
        GameSpaceSession.set(LicenseClient.GrantDeadline(System.currentTimeMillis()+60_000L,SystemClock.elapsedRealtime()+60_000L))

        service.panelState(panel,"fixture.target",1L,true,true)
        assertFalse(prefs.getBoolean("post_game",false))
        service.noteTerminalExitEvidence(owner()) // replaced/foreign controller is ignored
        assertFalse(prefs.getBoolean("post_game",false))
        service.noteTerminalExitEvidence(panel) // supplied terminal decision; no actual game probe
        assertTrue(prefs.getBoolean("post_game",false))
        assertEquals(TerminalExitHandoff.fingerprint(token),prefs.getString("terminalGrantFingerprint",null))
        assertFalse(prefs.all.values.contains(token))
        assertTrue(prefs.getBoolean("expanded",false))
        service.panelState(panel,"fixture.target",1L,false,false)
        assertTrue(prefs.getBoolean("post_game",false)) // animation/cleanup may hide; evidence must survive
        assertFalse(service.retractTerminalExitEvidence(owner()))
        assertTrue(service.retractTerminalExitEvidence(panel))
        assertFalse(prefs.contains("target"))

        service.panelState(panel,"fixture.target",1L,true,false)
        service.noteTerminalExitEvidence(panel)
        assertTrue(prefs.getBoolean("post_game",false))
        service.dismissPanel(panel)
        assertFalse(prefs.contains("target"))
        service.noteTerminalExitEvidence(panel)
        assertFalse(prefs.contains("target"))
    }

    @Test fun hostNeverPersistsTerminalWitnessWithoutCurrentAuthorizationOrSavedGrant() {
        val service = Robolectric.buildService(OverlayService::class.java).create().get()
        val panel=owner()
        ReflectionHelpers.setField(service,"h",panel)
        ShadowSettings.setCanDrawOverlays(true)
        val prefs=service.getSharedPreferences("overlay_visual_recovery",0)
        prefs.edit().clear().commit()
        service.getSharedPreferences("license_vault",0).edit().clear().commit()
        GameSpaceSession.set(LicenseClient.GrantDeadline(System.currentTimeMillis()+60_000L,SystemClock.elapsedRealtime()+60_000L))
        service.panelState(panel,"fixture.target",1L,true,false)
        service.noteTerminalExitEvidence(panel)
        assertFalse(prefs.getBoolean("post_game",false)) // signed grant is missing
        service.getSharedPreferences("license_vault",0).edit().putString("signed_grant","opaque-unit-test-fixture").commit()
        GameSpaceSession.set(null)
        service.noteTerminalExitEvidence(panel)
        assertFalse(prefs.getBoolean("post_game",false))
    }
}

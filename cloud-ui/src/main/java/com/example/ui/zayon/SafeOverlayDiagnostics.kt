package com.example.ui.zayon

import android.content.Intent
import com.example.guarly.cloud.resources.R
import com.example.ui.gamelab.DeviceStatus
import com.example.ui.gamelab.DeviceStatusPolicy
import com.zayon.optimize.ui.gamelab.TouchTestActivity

/** Read-only status or an explicit user-requested test within Guarly itself. */
internal object SafeOverlayDiagnostics {
    @JvmStatic fun openTouchTest(panel: OverlayPanelView, mode: Int) {
        val context = panel.context
        try {
            context.startActivity(Intent(context, TouchTestActivity::class.java)
                .putExtra("test", mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            panel.t.w(null, false)
        } catch (failure: RuntimeException) {
            panel.n(2, context.getString(R.string.gl_safe_test_failed))
        }
    }

    @JvmStatic fun showStatus(panel: OverlayPanelView, thermal: Boolean) {
        val context = panel.context
        panel.t.m.execute {
            val status = DeviceStatus.read(context.applicationContext)
            val label = if (thermal) when (status.thermal) {
                DeviceStatusPolicy.Thermal.NONE -> R.string.gl_status_idle
                DeviceStatusPolicy.Thermal.LIGHT -> R.string.gl_status_light
                DeviceStatusPolicy.Thermal.MODERATE -> R.string.gl_status_moderate
                DeviceStatusPolicy.Thermal.SEVERE -> R.string.gl_status_severe
                DeviceStatusPolicy.Thermal.CRITICAL -> R.string.gl_status_critical
                DeviceStatusPolicy.Thermal.EMERGENCY -> R.string.gl_status_emergency
                DeviceStatusPolicy.Thermal.SHUTDOWN -> R.string.gl_status_shutdown
                else -> null
            } else when (status.network) {
                DeviceStatusPolicy.Network.VALIDATED -> R.string.gl_status_validated
                DeviceStatusPolicy.Network.DISCONNECTED -> R.string.gl_status_no_network
                DeviceStatusPolicy.Network.SIGN_IN -> R.string.gl_status_portal
                DeviceStatusPolicy.Network.UNVALIDATED -> R.string.gl_status_unvalidated
                else -> null
            }
            val title = context.getString(if (thermal) R.string.gl_safe_heat_check else R.string.gl_safe_network_check)
            val value = label?.let { context.getString(it) } ?: "—"
            panel.t.l.post {
                if (!panel.t.M && panel.t.z === panel) panel.n(0, "$title: $value")
            }
        }
    }
}

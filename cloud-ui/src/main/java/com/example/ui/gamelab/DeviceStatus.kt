package com.example.ui.gamelab

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager

/** Passive device diagnostics. No probes, shell requests or settings changes. */
internal data class DeviceStatus(
    val thermal: DeviceStatusPolicy.Thermal,
    val batterySaver: Boolean?,
    val network: DeviceStatusPolicy.Network,
    val privateDns: Boolean?
) {
    companion object {
        fun read(context: Context): DeviceStatus {
            val power = context.getSystemService(PowerManager::class.java)
            val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching {
                power?.currentThermalStatus
            }.getOrNull() else null
            val saver = runCatching { power?.isPowerSaveMode }.getOrNull()
            val network = runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                    ?: return@runCatching DeviceStatusPolicy.Network.UNKNOWN to null
                val active = cm.activeNetwork
                val caps = active?.let(cm::getNetworkCapabilities)
                val status = DeviceStatusPolicy.network(
                    true, active != null, caps != null,
                    caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true,
                    caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                )
                val dns = if (Build.VERSION.SDK_INT >= 28 && active != null)
                    runCatching { cm.getLinkProperties(active)?.isPrivateDnsActive }.getOrNull()
                else null
                status to dns
            }.getOrDefault(DeviceStatusPolicy.Network.UNKNOWN to null)
            return DeviceStatus(DeviceStatusPolicy.thermal(thermal), saver, network.first, network.second)
        }
    }
}

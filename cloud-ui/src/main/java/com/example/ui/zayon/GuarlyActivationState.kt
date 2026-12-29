package com.example.ui.zayon

import com.example.guarly.cloud.resources.R
import com.example.data.shizuku.ShizukuStatus

/** Read-only snapshot of the existing access methods. Opening the sheet never starts a probe. */
internal data class GuarlyActivationState(
    val shizuku: ShizukuStatus,
    val rootAuthorized: Boolean,
    val adbConnected: Boolean,
    val managerLaunchable: Boolean
) {
    fun rows(strings: GuarlyProfileStrings): List<Pair<String,String>> = listOf(
        "Shizuku" to strings.shizukuLabel(shizuku),
        "ADB" to if (adbConnected) strings.s(R.string.profile_known_connection) else strings.s(R.string.profile_no_connection),
        "Root" to if (rootAuthorized) strings.s(R.string.profile_known_authorization) else strings.s(R.string.profile_no_authorization)
    )

    fun actionLabel(strings: GuarlyProfileStrings): String? = when (shizuku) {
        ShizukuStatus.NO_PERMISSION -> strings.s(R.string.profile_authorize_shizuku)
        ShizukuStatus.DISCONNECTED -> if (managerLaunchable) strings.s(R.string.profile_open_shizuku) else null
        else -> null
    }
}

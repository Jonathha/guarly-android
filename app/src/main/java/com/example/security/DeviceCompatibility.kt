package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.example.BuildConfig
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Local product compatibility: the release is intended for physical Android
 * mobile devices, not Android emulators or desktop Android environments.
 * This check does not classify tampering, modify stored keys, or report a device.
 */
internal object DeviceCompatibility {
    internal data class Profile(
        val hardware: String = "",
        val board: String = "",
        val product: String = "",
        val device: String = "",
        val model: String = "",
        val manufacturer: String = "",
        val brand: String = "",
        val desktopFeature: Boolean = false,
        val playGamesPc: Boolean = false
    )

    // Public platform and emulator product identifiers only. Do not treat
    // generic fingerprints, arbitrary code names, unusual ABI, or root as
    // proof of being a desktop/emulator. Match the field where a signal is meaningful.
    private val emulatorHardware = Regex(
        """^(?:ranchu|goldfish|qemu|vbox(?:86p?)?|virtualbox|cuttlefish|arcvm|waydroid|anbox|android[_-]x86)(?:[_-][a-z0-9]+)?$"""
    )
    private val emulatorProduct = Regex(
        """^(?:sdk_gphone(?:64)?(?:[_-].*)?|google_sdk(?:[_-].*)?|sdk_phone(?:[_-].*)?|sdk_x86(?:_64)?(?:[_-].*)?|generic_x86(?:_64)?(?:[_-].*)?|aosp_cf(?:[_-].*)?|android[_-]x86|waydroid|anbox)$"""
    )
    private val emulatorVendor = Regex(
        """^(?:bluestacks|nox(?:player)?|ldplayer|mumu(?:player)?|memu(?:play)?|gameloop|genymotion)(?:[ _-]+(?:app|player|play|emulator|android|[0-9]+))*$"""
    )
    private val explicitDesktopModel = Regex(
        """^(?:msi[ _-]+app[ _-]+player|android[ _-]+sdk[ _-]+built[ _-]+for(?:[ _-]+[a-z0-9_]+)*|windows[ _-]+subsystem[ _-]+for[ _-]+android)$"""
    )

    internal fun unsupported(profile: Profile): Boolean {
        if (profile.desktopFeature || profile.playGamesPc) return true
        fun normalized(value: String) = value.trim().lowercase(Locale.ROOT)
        if (listOf(profile.hardware, profile.board).any { emulatorHardware.matches(normalized(it)) }) return true
        if (listOf(profile.product, profile.device).any { emulatorProduct.matches(normalized(it)) }) return true
        if (listOf(profile.product, profile.device, profile.model, profile.manufacturer, profile.brand)
                .any { emulatorVendor.matches(normalized(it)) }) return true
        if (listOf(profile.model, profile.product, profile.device)
                .any { explicitDesktopModel.matches(normalized(it)) }) return true

        // Unknown vendor: require an explicit platform description and a
        // distinct virtual hardware declaration. Generic/empty values, ABI,
        // root and an unrelated native refusal are never evidence here.
        val virtualHardware = normalized(profile.hardware) in setOf("virtual", "virtual_machine", "virtualbox_guest")
        val virtualModel = normalized(profile.model) in setOf("android emulator", "android virtual device", "android virtual machine")
        return virtualHardware && virtualModel
    }

    internal fun shouldClose(debug: Boolean, profile: Profile): Boolean =
        !debug && unsupported(profile)

    /**
     * Application.attachBaseContext invokes this before content providers and
     * diagnostics. Debug builds retain the existing emulator test workflow.
     * No network, logging, file deletion, or server-side ban is performed.
     */
    fun closeUnsupportedRelease(context: Context) {
        if (BuildConfig.DEBUG) return
        val profile = Profile(
            hardware = Build.HARDWARE.orEmpty(),
            board = Build.BOARD.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            desktopFeature = runCatching {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_PC)
            }.getOrDefault(false),
            playGamesPc = runCatching {
                context.packageManager.hasSystemFeature("com.google.android.play.feature.HPE_EXPERIENCE")
            }.getOrDefault(false)
        )
        if (shouldClose(BuildConfig.DEBUG, profile)) closeOwnProcess()
        // The native compatibility read is deliberately independent of the
        // integrity watchdog and occurs before Application diagnostics start.
        closeNativeUnsupportedRelease(NativeGuard.platformCompatibility())
    }

    fun closeNativeUnsupportedRelease(verdict: NativeGuard.PlatformCompatibility) {
        if (!BuildConfig.DEBUG && verdict == NativeGuard.PlatformCompatibility.DECLARED_VIRTUAL)
            closeOwnProcess()
    }

    private fun closeOwnProcess() {
        Process.killProcess(Process.myPid())
        exitProcess(0)
    }
}

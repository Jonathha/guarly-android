package com.example.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCompatibilityTest {
    private val samsung = DeviceCompatibility.Profile(
        hardware = "mt6768", board = "a05m", product = "a05mxx", device = "a05m",
        model = "SM-A055M", manufacturer = "samsung", brand = "samsung"
    )

    @Test fun physicalPhonesAndGenericMetadataAreNotBlocked() {
        assertFalse(DeviceCompatibility.unsupported(samsung))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(product = "generic_arm64", device = "aosp")))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(device = "goldfish_special_phone")))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(model = "Galaxy Nox Edition")))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(model = "Noxus Mobile", product = "mumuplus")))
        assertFalse(DeviceCompatibility.unsupported(DeviceCompatibility.Profile()))
    }

    @Test fun unknownVendorRequiresIndependentExplicitDeclarations() {
        val modelOnly = samsung.copy(model = "Android Virtual Device")
        val hardwareOnly = samsung.copy(hardware = "virtual")
        val both = modelOnly.copy(hardware = "virtual")
        assertFalse(DeviceCompatibility.unsupported(modelOnly))
        assertFalse(DeviceCompatibility.unsupported(hardwareOnly))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(hardware = "x86_64", model = "unknown")))
        assertFalse(DeviceCompatibility.unsupported(samsung.copy(board = "x86", device = "x86")))
        assertTrue(DeviceCompatibility.shouldClose(false, both))
        assertFalse(DeviceCompatibility.shouldClose(true, both))
        assertTrue(DeviceCompatibility.shouldClose(false, samsung.copy(playGamesPc = true)))
        assertFalse(DeviceCompatibility.shouldClose(true, samsung.copy(playGamesPc = true)))
    }

    @Test fun knownDesktopAndEmulatorProfilesAreUnsupported() {
        val profiles = listOf(
            DeviceCompatibility.Profile(hardware = "ranchu"),
            DeviceCompatibility.Profile(hardware = "goldfish"),
            DeviceCompatibility.Profile(product = "sdk_gphone64_arm64"),
            DeviceCompatibility.Profile(product = "google_sdk"),
            DeviceCompatibility.Profile(device = "generic_x86_64"),
            DeviceCompatibility.Profile(manufacturer = "BlueStacks"),
            DeviceCompatibility.Profile(model = "MSI App Player"),
            DeviceCompatibility.Profile(model = "NoxPlayer"),
            DeviceCompatibility.Profile(brand = "LDPlayer"),
            DeviceCompatibility.Profile(model = "MuMu Player"),
            DeviceCompatibility.Profile(device = "memu"),
            DeviceCompatibility.Profile(model = "GameLoop"),
            DeviceCompatibility.Profile(manufacturer = "Genymotion"),
            DeviceCompatibility.Profile(hardware = "vbox86p"),
            DeviceCompatibility.Profile(product = "aosp_cf_arm64_phone"),
            DeviceCompatibility.Profile(model = "Windows Subsystem for Android"),
            DeviceCompatibility.Profile(device = "waydroid"),
            DeviceCompatibility.Profile(product = "anbox"),
            DeviceCompatibility.Profile(product = "android-x86"),
            DeviceCompatibility.Profile(hardware = "arcvm"),
            samsung.copy(desktopFeature = true)
        )
        for (profile in profiles) {
            assertTrue("Expected unsupported profile: $profile", DeviceCompatibility.unsupported(profile))
            assertTrue(DeviceCompatibility.shouldClose(debug = false, profile = profile))
            assertFalse(DeviceCompatibility.shouldClose(debug = true, profile = profile))
        }
        assertFalse(DeviceCompatibility.shouldClose(debug = false, profile = samsung))
    }
}

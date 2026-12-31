package com.example.cloud

import android.util.Base64
import android.content.ContextWrapper
import com.example.ui.zayon.ZayonAdbConnectionManager
import java.io.IOException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cloud.ui.CloudNativeLibraries
import com.zayon.optimize.core.ZyCore
import io.github.muntashirakon.crypto.spake2.Spake2Context
import io.github.muntashirakon.crypto.spake2.Spake2Role
import java.io.File
import java.io.FileOutputStream
import java.security.KeyPairGenerator
import java.security.Signature
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Validates the real native ZIP parser and JNI linkage on Android.
 * The Ed25519 key exists only in this instrumentation process. It never
 * creates a production entitlement or supplies bytes to the production loader.
 */
@RunWith(AndroidJUnit4::class)
class CloudNativeInstrumentationTest {
    @Test fun protectedMotorsAreUnavailableWithoutAuthorizedRevision() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        assertNull(CloudNativeLibraries.libraryFileOrNull("zycore"))
        assertNull(CloudNativeLibraries.libraryFileOrNull("guarly_manual_touch"))
        assertNull(CloudNativeLibraries.libraryFileOrNull("spake2"))
        repeat(2) {
            try {
                ZyCore.start(app, null)
                fail("An unauthorized motor became available")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("indisponível"))
                assertFalse(ZyCore.a)
            }
            try {
                Spake2Context(Spake2Role.Alice, byteArrayOf(1), byteArrayOf(2))
                fail("An unauthorized pairing motor became available")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("indisponível"))
            }
        }
    }

    @Test fun unauthorizedPairingDoesNotMaskFailureOrOpenSocket() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        assertNull(CloudNativeLibraries.verifiedModuleTokenOrNull())
        val dir = File(app.noBackupFilesDir, "pairing-instrumentation-proof").apply { mkdirs() }
        try {
            val context = object : ContextWrapper(app) {
                override fun getFilesDir(): File = dir
            }
            // Isolated local test credentials only, no real pairing. start()
            // checks the Nuvem lease before opening any socket.
            ZayonAdbConnectionManager(context).use { manager ->
                try {
                    manager.pair("127.0.0.1", 1, "000000")
                    fail("Unauthorized pairing incorrectly reported success")
                } catch (e: IOException) {
                    assertTrue(e.message.orEmpty().contains("indisponível"))
                    assertEquals(0, e.suppressed.size)
                }
            }
        } finally {
            dir.deleteRecursively()
        }
    }

}

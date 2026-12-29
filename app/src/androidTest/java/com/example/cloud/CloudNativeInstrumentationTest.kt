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

    @Test fun verifiedFixtureExtractsAndInvokesActualJniWithoutDeviceEffects() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Run with nativeZip and nativeSha256 fixture arguments",
            args.getString("nativeZip") != null)
        val fixture = requireNotNull(args.getString("nativeZip"))
        val hash = requireNotNull(args.getString("nativeSha256"))
        require(fixture == "native-features.zip" && SHA256.matches(hash))
        val app = instrumentation.targetContext.applicationContext
        val dir = File(app.noBackupFilesDir, "native-instrumentation-proof").apply { mkdirs() }
        val archiveFile = File(dir, fixture)
        if (archiveFile.exists()) assertTrue(archiveFile.delete())
        FileOutputStream(archiveFile).use { output ->
            assertTrue(archiveFile.setReadOnly())
            instrumentation.context.assets.open("cloud-proof/$fixture").use { it.copyTo(output) }
            output.fd.sync()
        }
        try {
            assertEquals(hash, CloudStore.sha256(archiveFile))
            val abis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            val abi = CloudNativeLibraries.processAbi(app, shell = false)
            assertTrue(abi in abis)
            val base = CloudBase("a".repeat(64), 720, "b".repeat(64))
            fun module(id: String, kind: String, sha: String, size: Long, dependencies: List<String>, supported: List<String>) =
                JSONObject().put("id", id).put("name", id).put("kind", kind).put("sha256", sha)
                    .put("sizeBytes", size).put("minSdk", 24).put("dependencies", JSONArray(dependencies))
                    .put("abis", JSONArray(supported))
            val nativeId = "native-features"
            val manifest = JSONObject().put("schema", 1).put("purpose", "guarly-cloud-manifest-v1")
                .put("appId", "com.jonathha.ffgameoptimizer").put("sourceCommit", "c".repeat(40))
                .put("revisionId", "12345678-1234-4567-89ab-123456789abc").put("generation", 1)
                .put("hostContract", base.host).put("base", JSONObject()
                    .put("versionCode", base.code).put("apkSha256", base.apk))
                .put("modules", JSONArray()
                    .put(module("ui-shell", CLOUD_DEX_KIND, "d".repeat(64), 1L, listOf(nativeId), emptyList()))
                    .put(module(nativeId, CLOUD_NATIVE_KIND, hash, archiveFile.length(), emptyList(), abis)))
            val provider = BouncyCastleProvider()
            val key = KeyPairGenerator.getInstance("Ed25519", provider).generateKeyPair()
            val bytes = manifest.toString().toByteArray(Charsets.UTF_8)
            val sig = Signature.getInstance("Ed25519", provider).run { initSign(key.private); update(bytes); sign() }
            fun encoded(value: ByteArray) = Base64.encodeToString(value, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val token = encoded(bytes) + "." + encoded(sig)
            val signed = CloudManifest.verify(token, base) { payload, signature ->
                Signature.getInstance("Ed25519", provider).run { initVerify(key.public); update(payload); verify(signature) }
            }
            assertFalse("Fixture must not be accepted as a production signature", verifyCloudSignature(bytes, sig))
            val m = signed.modules.single { it.id == nativeId }
            val entry = CloudNativeBundle.Archive(m.id, archiveFile, m.hash, m.bytes, m.abis)
            assertNull(CloudNativeBundle.extract(emptyList(), abi, dir))
            val extracted = requireNotNull(CloudNativeBundle.extract(listOf(entry), abi, dir))
            assertEquals(abi == "arm64-v8a", extracted.libraries.containsKey("zycore"))
            assertEquals(abi == "arm64-v8a", extracted.libraries.containsKey("spake2"))
            val touchFile = requireNotNull(extracted.libraries["guarly_manual_touch"]?.verifiedFile())
            assertFalse(touchFile.canWrite())
            if (abi != "arm64-v8a") {
                val unsupported = runCatching { CloudNativeBundle.extract(listOf(entry), abi, dir, "zycore") }
                assertTrue("ARM-only motor must be unavailable for $abi", unsupported.isFailure)
                assertTrue(runCatching { CloudNativeBundle.extract(listOf(entry), abi, dir, "spake2") }.isFailure)
            }

            // JNI export takes null and returns null before opening any input
            // path, probing hardware, applying settings or creating a uinput node.
            // A missing export throws UnsatisfiedLinkError, rather than passing.
            System.load(touchFile.absolutePath)
            val discovery = Class.forName("com.example.ui.zayon.touch.ManualTouchDiscovery")
            val noAbs = discovery.getDeclaredMethod("nativeNoAbsProof", String::class.java)
            noAbs.isAccessible = true
            assertNull(noAbs.invoke(null, *arrayOfNulls<Any>(1)))
        } finally {
            dir.deleteRecursively()
        }
    }
}

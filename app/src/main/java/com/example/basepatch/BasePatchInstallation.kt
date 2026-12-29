package com.example.basepatch

import android.content.Context
import android.os.Build
import android.os.Process
import com.example.BuildConfig
import com.example.R
import com.example.cloud.SHA256
import com.example.license.LicenseClient
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Exact installed package and the actual packaged bytes of the registered slots. */
internal data class BasePatchInstallation(
    val hostContract: String,
    val versionCode: Int,
    val apkSha256: String,
    val abi: String,
    val originals: Map<String, BasePatchDigest>
) {
    init {
        require(SHA256.matches(hostContract) && SHA256.matches(apkSha256) &&
            versionCode > 0 && abi in BasePatchSlots.nativeAbis)
        require(originals.keys == BasePatchSlots.ids)
        originals.forEach { (id, digest) ->
            require(SHA256.matches(digest.sha256) && digest.bytes in 1..BasePatchSlots.maxBytes(id))
        }
    }

    companion object {
        internal fun processAbi(supported: Array<String>, nativeDir: String?, architecture: String?): String {
            val known = supported.filter { it in BasePatchSlots.nativeAbis }
            val directory = when (nativeDir?.substringAfterLast('/')) {
                "arm64" -> "arm64-v8a"
                "arm" -> "armeabi-v7a"
                "x86_64" -> "x86_64"
                "x86" -> "x86"
                else -> null
            }
            val machine = when (architecture?.lowercase(java.util.Locale.ROOT)) {
                "aarch64", "arm64" -> "arm64-v8a"
                "arm", "armv7", "armv7l" -> "armeabi-v7a"
                "x86_64", "amd64" -> "x86_64"
                "x86", "i386", "i686" -> "x86"
                else -> null
            }
            return directory?.takeIf { it in known } ?: machine?.takeIf { it in known }
                ?: known.singleOrNull() ?: error("ABI do processo não confirmada.")
        }

        fun read(context: Context): BasePatchInstallation {
            val app = context.applicationContext
            val supported = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
            val abi = processAbi(supported, app.applicationInfo.nativeLibraryDir, System.getProperty("os.arch"))
            val apk = File(app.applicationInfo.sourceDir)
            val native = ZipFile(apk).use { zip ->
                val entry = requireNotNull(zip.getEntry("lib/$abi/libkey_ui.so"))
                require(!entry.isDirectory && entry.size in 1..BasePatchSlots.maxBytes(BasePatchSlots.KEY_UI))
                zip.getInputStream(entry).use { digest(it, BasePatchSlots.maxBytes(BasePatchSlots.KEY_UI)) }
                    .also { require(it.bytes == entry.size) }
            }
            // If Android extracted the library, ensure the baseline it will
            // load still corresponds to the bytes in the installed APK.
            app.applicationInfo.nativeLibraryDir?.let { dir ->
                val extracted = File(dir, "libkey_ui.so")
                if (extracted.exists()) require(extracted.isFile &&
                    extracted.inputStream().use { digest(it, BasePatchSlots.maxBytes(BasePatchSlots.KEY_UI)) } == native)
            }
            fun font(resource: Int, slot: String) = app.resources.openRawResource(resource).use {
                digest(it, BasePatchSlots.maxBytes(slot))
            }
            return BasePatchInstallation(
                BuildConfig.CLOUD_HOST_CONTRACT, BuildConfig.VERSION_CODE,
                LicenseClient.apkSha256(app), abi,
                mapOf(BasePatchSlots.KEY_UI to native,
                    BasePatchSlots.HEADING to font(R.font.oxanium_bold, BasePatchSlots.HEADING),
                    BasePatchSlots.BODY to font(R.font.chakra_petch_semibold, BasePatchSlots.BODY),
                    BasePatchSlots.STARTUP_PRESENTATION to app.assets.open(StartupPresentation.ASSET).use {
                        digest(it, BasePatchSlots.maxBytes(BasePatchSlots.STARTUP_PRESENTATION))
                    }, BasePatchSlots.INTEGRITY_SIGNALS to app.assets.open(IntegritySignals.ASSET).use {
                        digest(it, BasePatchSlots.maxBytes(BasePatchSlots.INTEGRITY_SIGNALS))
                    })
            )
        }

        fun digest(input: InputStream, maxBytes: Long): BasePatchDigest {
            val hash = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var bytes = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                bytes += count
                require(bytes <= maxBytes) { "Componente local excede o tamanho permitido." }
                hash.update(buffer, 0, count)
            }
            require(bytes > 0)
            return BasePatchDigest(hash.digest().joinToString("") { "%02x".format(it) }, bytes)
        }
    }
}

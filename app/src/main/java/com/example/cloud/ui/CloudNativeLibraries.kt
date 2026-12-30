package com.example.cloud.ui

import android.content.Context
import android.os.Build
import android.os.Process
import com.example.basepatch.BasePatchInstallation
import java.io.File

/** Access to a library from the exact, signed, authorized Nuvem generation.
 * No installed feature-library fallback and no arbitrary executable paths. */
object CloudNativeLibraries {
    @JvmStatic fun libraryFileOrNull(name: String): File? {
        val library = CloudUiRuntime.nativeLibrary(name) ?: return null
        val verified = runCatching { library.verifiedFile() }.getOrNull()
        if (CloudUiRuntime.nativeLibrary(name) !== library) return null
        if (verified == null) reportLoadFailure(name)
        return verified
    }

    @JvmStatic fun moduleIdOrNull(name: String): String? = CloudUiRuntime.nativeLibrary(name)?.archive?.moduleId
    @JvmStatic fun verifiedModuleTokenOrNull(): String? = CloudUiRuntime.nativeManifestToken()
    @JvmStatic fun reportLoadFailure(name: String) = CloudUiRuntime.reportNativeFailure(name)

    internal fun processAbi(context: Context, shell: Boolean): String {
        val supported = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        // The app's nativeLibraryDir selects its installed ABI. For app_process
        // UserService the actual process architecture must be used instead.
        return BasePatchInstallation.processAbi(supported,
            context.applicationInfo.nativeLibraryDir.takeUnless { shell },System.getProperty("os.arch"))
    }

}

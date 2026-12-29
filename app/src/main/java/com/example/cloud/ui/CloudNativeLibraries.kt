package com.example.cloud.ui

import android.content.Context
import android.os.Build
import android.os.Process
import android.system.Os
import android.system.OsConstants
import com.example.BuildConfig
import com.example.basepatch.BasePatchInstallation
import com.example.cloud.CloudBase
import com.example.cloud.CloudManifest
import com.example.cloud.CloudNativeBundle
import com.example.cloud.CloudStore
import com.example.cloud.CLOUD_NATIVE_KIND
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

    /** For the separately privileged owner-checked UserService, pass the signed
     * archive itself (via FD), never a mutable app-private path or bare .so hash. */
    @JvmStatic fun moduleArchiveOrNull(name: String): File? {
        val library = CloudUiRuntime.nativeLibrary(name) ?: return null
        val verified = runCatching { library.archive.verify(); library.archive.file }.getOrNull()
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

    /** Owner-checked Shizuku shell process only. The service copies the FD to a
     * unique UID-private directory, and independently checks the exact installed
     * APK, signature, module ID/ABI, ZIP digest/length and the ELF before loading.
     * This method never executes code or accepts an app-supplied expected hash. */
    @JvmStatic fun extractForService(context: Context, token: String, moduleId: String,
                                     archive: File, name: String, destination: File): File {
        require(Process.myUid() == 2000 && CloudNativeBundle.safeName(name)) { "Shell owner required" }
        val parent = requireNotNull(destination.absoluteFile.parentFile)
        val shellRoot = File("/data/local/tmp").canonicalFile
        require(parent.parentFile == shellRoot && parent.canonicalFile == parent.absoluteFile &&
            parent.name.matches(Regex("guarly-touch-[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) &&
            destination.name == "verified" && destination.canonicalFile == destination.absoluteFile &&
            archive.name == "native.zip" && archive.absoluteFile.parentFile == parent && archive.canonicalFile == archive.absoluteFile)
        for (dir in listOf(parent,destination)) {
            val stat = Os.lstat(dir.absolutePath)
            require(OsConstants.S_ISDIR(stat.st_mode) && stat.st_uid == Process.myUid() && (stat.st_mode and 0x1ff) == 0x1c0)
        }
        val fileStat = Os.lstat(archive.absolutePath)
        require(OsConstants.S_ISREG(fileStat.st_mode) && fileStat.st_uid == Process.myUid() &&
            (fileStat.st_mode and 0x1ff) == 0x100)
        // Do not derive an installed hash from claims in the supplied manifest.
        require(context.packageName == BuildConfig.APPLICATION_ID)
        val apk = File(context.applicationInfo.sourceDir)
        require(apk.isFile && apk.length() > 0)
        val expected = CloudBase(BuildConfig.CLOUD_HOST_CONTRACT,BuildConfig.VERSION_CODE,CloudStore.sha256(apk))
        val manifest = CloudManifest.verify(token,expected)
        require(manifest.hasNativeFeatures() && manifest.hasEncryptedModules())
        val module = requireNotNull(manifest.modules.singleOrNull { it.id == moduleId && it.kind == CLOUD_NATIVE_KIND })
        val artifact = CloudNativeBundle.Archive(module.id,archive.absoluteFile,module.hash,module.bytes,module.abis)
        val abi = processAbi(context,shell = true)
        require(abi in module.abis)
        val extracted = requireNotNull(CloudNativeBundle.extract(listOf(artifact),abi,destination,name))
        return requireNotNull(extracted.libraries[name]?.verifiedFile()) { "Motor Nuvem indisponível para a ABI do serviço." }
    }
}


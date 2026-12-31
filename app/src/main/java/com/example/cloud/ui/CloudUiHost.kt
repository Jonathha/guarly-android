package com.example.cloud.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.BuildConfig
import com.example.cloud.CloudBase
import com.example.cloud.CloudManifest
import com.example.cloud.CLOUD_NATIVE_KIND
import com.example.cloud.CloudNativeBundle
import com.example.cloud.CloudStaleSession
import com.example.license.LicenseClient
import com.example.ui.zayon.CloudGameEffects
import com.example.cloud.CloudActiveRevision
import com.example.cloud.CloudUpdateCoordinator
import com.example.cloud.CloudStore
import com.example.data.logs.AppLogStore
import com.example.data.logs.StartupLogCopy
import dalvik.system.DexClassLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/** Only the verified, process-pinned cloud generation is a source of presentation code. */
internal object CloudUiRuntime {
    const val MODULE_ID = "ui-shell"
    const val ENTRY = "com.example.cloud.features.RealCloudUiEntry"

    private var pinned: Loaded? = null
    // Once native-enabled module code can execute, a failure requires a fresh
    // process: JNI/SONAME mappings cannot be undone by swapping DexClassLoaders.
    private var nativeExecutionRevision: String? = null
    private var interruptedRevision: String? = null
    private var nativeFailureQueued: String? = null
    private val failedNativeNames = mutableSetOf<String>()
    private val recoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var failedRevision: String? = null
    @Volatile private var persistedFailedRevision: String? = null
    private val drawWitness = PresentationDrawWitness()
    val hasDrawn: Boolean get() = drawWitness.homeDrawn
    val hasVerifiedPresentationDrawn: Boolean get() = drawWitness.presentationDrawn

    @Synchronized fun requiresFreshProcess(revisionId: String) = nativeExecutionRevision == revisionId
    @Synchronized fun hadNativeFailure(revisionId: String) = nativeFailureQueued == revisionId
    fun failed(revisionId: String) { failedRevision = revisionId }
    fun isFailed(revisionId: String) = failedRevision == revisionId
    fun failurePersisted(revisionId: String) = persistedFailedRevision == revisionId
    fun markFailurePersisted(revisionId: String) { persistedFailedRevision = revisionId }
    fun drawn() {
        if (drawWitness.drawHome()) AppLogStore.milestone("cloud", "Home Nuvem desenhada e confirmada")
    }

    fun presentationDrawn(route: ProvisionalHomeRoute) {
        if (drawWitness.drawPresentation())
            AppLogStore.milestone("cloud", "Apresentação Nuvem desenhada: ${route.name}")
    }
    internal data class Loaded(
        val revisionId: String,
        val entry: Class<out CloudUiEntry>,
        val resourceArchive: File,
        val launchPolicy: CloudGameSpaceLaunchPolicy,
        val gfxPresetPolicy: CloudGfxPresetPolicy,
        val frameRatePolicy: CloudFrameRatePolicy,
        val deviceMetricsPolicy: CloudDeviceMetricsPolicy,
        val gameEffects: CloudGameEffects?,
        val app: Context,
        val manifestToken: String?,
        val native: CloudNativeBundle.NativeSet?
    )

    /** All presentation contexts use the same verified revision and loader as Home. */
    @JvmStatic
    @Synchronized
    fun resourceContext(host: Context): Context {
        val loaded = checkNotNull(pinned) { "Cloud presentation is not loaded in this process" }
        check(!isFailed(loaded.revisionId)) { "Cloud UI requires a fresh process" }
        return CloudUiResourceContext.create(host, loaded.resourceArchive, checkNotNull(loaded.entry.classLoader))
    }

    private fun extractResourceArchive(primary: File, cache: File): File {
        val folder = File(cache, "resources")
        check(folder.isDirectory || folder.mkdirs()) { "Cloud resource cache unavailable" }
        val temp = File.createTempFile("cloud-resources-", ".tmp", folder)
        try {
            ZipFile(primary).use { zip ->
                val item = requireNotNull(zip.getEntry("guarly-cloud/resources/ui-resources.apk")) {
                    "Cloud presentation resource archive missing"
                }
                // Same absolute artifact bound used by the signed CloudManifest.
                require(!item.isDirectory && item.size in 1L..250_000_000L) {
                    "Cloud presentation archive size invalid"
                }
                zip.getInputStream(item).use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            check(copied <= item.size) { "Cloud resource archive exceeds its declared size" }
                            output.write(buffer, 0, count)
                        }
                        check(copied == item.size) { "Cloud resource archive incomplete" }
                    }
                }
            }
            val digest = CloudStore.sha256(temp)
            val installed = File(folder, "$digest.apk")
            if (installed.exists()) {
                if (installed.isFile && !installed.canWrite() && CloudStore.sha256(installed) == digest) {
                    return installed
                }
                check(installed.delete()) { "Cannot replace damaged cloud resource cache" }
            }
            check(temp.setReadOnly() && temp.renameTo(installed)) { "Cannot stage cloud resource archive" }
            return installed
        } finally {
            temp.delete()
        }
    }

    /** App components use the very same verified generation already opened by Home. */
    @JvmStatic
    @Synchronized
    fun <T : Any> createFeature(entryName: String, expectedType: Class<T>): T {
        val loaded = checkNotNull(authorizedLoaded()) { "Cloud features require an active KEY lease" }
        val loader = checkNotNull(loaded.entry.classLoader)
        return verifiedFeature(loader, entryName, expectedType)
    }

    private fun <T : Any> verifiedFeature(loader: ClassLoader, entryName: String, expectedType: Class<T>): T {
        val feature = loader.loadClass(entryName).asSubclass(expectedType)
        check(feature.classLoader === loader) { "Cloud feature duplicated in the host APK" }
        return feature.getDeclaredConstructor().newInstance()
    }

    @JvmStatic @Synchronized
    fun gameSpaceLaunchPolicyOrNull(): CloudGameSpaceLaunchPolicy? =
        authorizedLoaded()?.launchPolicy

    @JvmStatic @Synchronized
    fun gfxPresetPolicyOrNull(): CloudGfxPresetPolicy? =
        authorizedLoaded()?.gfxPresetPolicy

    @JvmStatic @Synchronized
    fun frameRatePolicyOrNull(): CloudFrameRatePolicy? =
        authorizedLoaded()?.frameRatePolicy

    @JvmStatic @Synchronized
    fun deviceMetricsPolicyOrNull(): CloudDeviceMetricsPolicy? =
        authorizedLoaded()?.deviceMetricsPolicy

    @JvmStatic @Synchronized
    fun gameEffectsOrNull(): CloudGameEffects? = authorizedLoaded()?.gameEffects

    @Synchronized internal fun requireActiveLease(app: Context, revisionId: String) {
        if (CloudUpdateCoordinator.activeRevision(app)?.revisionId != revisionId) {
            if (nativeExecutionRevision == revisionId) interruptedRevision = revisionId
            throw CloudStaleSession()
        }
    }

    private fun debugFixture(id: String) = BuildConfig.DEBUG &&
        id.matches(Regex("instrumentation-[a-f0-9]{64}"))

    private fun authorizedLoaded(): Loaded? = pinned?.takeIf {
        !isFailed(it.revisionId) && if (it.manifestToken == null) debugFixture(it.revisionId)
        else CloudUpdateCoordinator.activeRevision(it.app)?.revisionId == it.revisionId
    }

    /** Return protected bytes only while the process-pinned generation has a
     * current license lease. No local library or unsigned path is a fallback. */
    private fun nativeAuthorized(): Loaded? = authorizedLoaded()?.takeIf { it.manifestToken != null }

    @Synchronized fun nativeLibrary(name: String): CloudNativeBundle.Library? {
        if (!CloudNativeBundle.safeName(name) || name in failedNativeNames) return null
        return nativeAuthorized()?.native?.libraries?.get(name)
    }

    @Synchronized fun nativeManifestToken(): String? = nativeAuthorized()?.manifestToken

    /** A feature-specific, authenticated library was present for this ABI, but
     * native loading/initialization failed. Preserve the working running process
     * and prepare rollback for the next launch, never hot-swap JNI. */
    @Synchronized fun reportNativeFailure(name: String) {
        val loaded = nativeAuthorized() ?: return
        if (loaded.native?.libraries?.containsKey(name) != true) return
        failedNativeNames.add(name)
        if (nativeFailureQueued == loaded.revisionId) return
        nativeFailureQueued = loaded.revisionId
        recoveryScope.launch {
            try {
                CloudUpdateCoordinator.reportFailedForNextLaunch(loaded.app, loaded.revisionId)
                markFailurePersisted(loaded.revisionId)
            } catch (error: Exception) {
                AppLogStore.error("cloud", "Não foi possível salvar a recuperação do motor Nuvem", error)
                synchronized(this@CloudUiRuntime) {
                    if (nativeFailureQueued == loaded.revisionId) nativeFailureQueued = null
                }
            }
        }
    }

    @Synchronized
    fun load(context: Context, revision: CloudActiveRevision): Loaded {
        check(!isFailed(revision.revisionId)) { "Cloud UI requires a fresh process" }
        pinned?.let {
            check(it.revisionId == revision.revisionId && it.manifestToken == revision.manifestToken) {
                "Cloud UI already pinned to another generation"
            }
            if (authorizedLoaded() !== it) throw CloudStaleSession()
            return it
        }
        if (interruptedRevision != null) throw CloudStaleSession()
        check(nativeExecutionRevision == null) { "Cloud native generation requires a fresh process" }
        val app = context.applicationContext ?: context
        val signed = revision.manifestToken?.let { token ->
            requireActiveLease(app,revision.revisionId)
            CloudManifest.verify(token, CloudBase(BuildConfig.CLOUD_HOST_CONTRACT, BuildConfig.VERSION_CODE,
                LicenseClient.apkSha256(app))).also { manifest ->
                require(manifest.revision == revision.revisionId && manifest.modules.map { it.id }.toSet() == revision.modules.keys)
                require(manifest.hasRetiredTouchFreeFeatures() && manifest.hasSecurityStage() && manifest.hasEncryptedModules()) {
                    "Geração Nuvem sem motores protegidos."
                }
                require(revision.nativeModules == manifest.modules.filter { it.kind == CLOUD_NATIVE_KIND }
                    .associate { it.id to it.abis })
                manifest.modules.forEach { module ->
                    val artifact = revision.modules.getValue(module.id)
                    require(artifact.length() == module.bytes && artifact.nameWithoutExtension == module.hash)
                }
            }
        }
        // The existing Android instrumentation passes a hash-pinned DEX-only
        // fixture directly. It cannot install/execute native archives or access the
        // protected API; real coordinator revisions always carry the signed token.
        require(signed != null || (debugFixture(revision.revisionId) && revision.nativeModules.isEmpty()))
        val primary = requireNotNull(revision.modules[MODULE_ID]) { "Cloud UI artifact missing" }
        // All files are part of a verified compatible generation from the coordinator.
        // No unrelated or unverified path is looked up by the individual screens.
        val dexModules = revision.modules.filterKeys { it !in revision.nativeModules }
        val files = (listOf(primary) + dexModules.toSortedMap().values)
            .distinctBy { it.canonicalPath }
        files.forEach { file ->
            require(file.isFile && file.length() > 0) { "Cloud UI artifact unavailable" }
            require(!file.canWrite()) { "Cloud UI executable artifact is writable" }
            require(file.extension == "jar" && CloudStore.sha256(file) == file.nameWithoutExtension) {
                "Cloud UI executable artifact integrity failed"
            }
        }
        val codeCache = File(context.codeCacheDir, "cloud-ui")
        require(codeCache.isDirectory || codeCache.mkdirs()) { "Cloud UI code cache unavailable" }
        val nativeCache = File(codeCache, "native")
        val nativeArchives = signed?.modules?.filter { it.kind == CLOUD_NATIVE_KIND }?.map { module ->
            val artifact = revision.modules.getValue(module.id)
            require(artifact.extension == "zip" && artifact.nameWithoutExtension == module.hash)
            CloudNativeBundle.Archive(module.id, artifact, module.hash, module.bytes, module.abis)
        }.orEmpty()
        val native = if (nativeArchives.isEmpty()) null else
            CloudNativeBundle.extract(nativeArchives, CloudNativeLibraries.processAbi(app, shell = false), nativeCache)
        if (signed != null) requireActiveLease(app,revision.revisionId)
        val loader = DexClassLoader(
            files.joinToString(File.pathSeparator) { it.canonicalPath },
            codeCache.absolutePath,
            native?.directory?.absolutePath,
            CloudUiEntry::class.java.classLoader
        )
        // Do not accidentally use a second local Home: the parent must not contain
        // the feature entry and the loaded class must belong to this artifact loader.
        val parentContainsEntry = runCatching {
            CloudUiEntry::class.java.classLoader?.loadClass(ENTRY)
        }.getOrNull()
        check(parentContainsEntry == null) { "Cloud entry duplicated in the host APK" }
        val entry = loader.loadClass(ENTRY).asSubclass(CloudUiEntry::class.java)
        check(entry.classLoader === loader) { "Cloud entry did not load from its artifact" }
        val archive = extractResourceArchive(primary, codeCache)
        // Fail before exposing the feature entry if the actual resource package
        // cannot be opened. No local duplicate screen is substituted.
        CloudUiResourceContext.create(context, archive, loader)
        val gameSpaceDefaults = GameSpaceDefaults.readFromVerifiedJar(primary)
        // These policies are part of the same essential, verified generation
        // as its screens. Resolve the real classes before publishing the
        // generation; callers read pinned instances instead of reflecting per
        // action or telemetry sample.
        // Class constructors from the signed DEX can now resolve JNI via the
        // native search path. Never try another generation in this process after
        // this point, even if a constructor fails after a partial native load.
        if (signed != null) requireActiveLease(app,revision.revisionId)
        if (native != null) nativeExecutionRevision = revision.revisionId
        val launchPolicy = verifiedFeature(loader, "com.example.cloud.features.RealCloudGameSpaceLaunchPolicy",
            CloudGameSpaceLaunchPolicy::class.java)
        if (signed != null) requireActiveLease(app,revision.revisionId)
        val gfxPresetPolicy = verifiedFeature(loader, "com.example.cloud.features.RealCloudGfxPresetPolicy",
            CloudGfxPresetPolicy::class.java)
        if (signed != null) requireActiveLease(app,revision.revisionId)
        val frameRatePolicy = verifiedFeature(loader, "com.example.cloud.features.RealCloudFrameRatePolicy",
            CloudFrameRatePolicy::class.java)
        if (signed != null) requireActiveLease(app,revision.revisionId)
        val deviceMetricsPolicy = verifiedFeature(loader, "com.example.cloud.features.RealCloudDeviceMetricsPolicy",
            CloudDeviceMetricsPolicy::class.java)
        if (signed != null) requireActiveLease(app,revision.revisionId)
        val effects = if (signed != null) verifiedFeature(loader, "com.example.cloud.features.RealCloudGameEffects",
            CloudGameEffects::class.java) else try {
            verifiedFeature(loader, "com.example.cloud.features.RealCloudGameEffects", CloudGameEffects::class.java)
        } catch (_: ClassNotFoundException) { null }
        // Only extracted copies, never verified JARs or last-known-good revisions.
        // A rollback can re-extract its own archive on the next process.
        archive.parentFile?.listFiles()?.forEach { cached ->
            if (cached != archive && cached.isFile &&
                (cached.name.matches(Regex("[0-9a-f]{64}[.]apk")) ||
                    (cached.name.startsWith("cloud-resources-") && cached.name.endsWith(".tmp")))) {
                if (!cached.delete()) AppLogStore.warn("cloud", "Não foi possível limpar uma cópia de recursos antiga")
            }
        }
        if (signed != null) requireActiveLease(app,revision.revisionId)
        return Loaded(revision.revisionId, entry, archive, launchPolicy, gfxPresetPolicy,
            frameRatePolicy, deviceMetricsPolicy, effects, app, revision.manifestToken, native).also {
            GameSpaceDefaults.pin(gameSpaceDefaults)
            pinned = it
            runCatching { CloudNativeBundle.prune(nativeCache, native?.directory) }
                .onFailure { AppLogStore.warn("cloud", "Não foi possível limpar bibliotecas Nuvem extraídas antigas") }
        }
    }
}

private class CloudNativeProcessRecovery(val revisionId: String, cause: Throwable) : Exception(cause)

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

@Composable
internal fun CloudUiHost(
    remoteConfirmed: Boolean,
    initialRoute: ProvisionalHomeRoute? = null,
    waitingPresentation: (@Composable () -> Unit)? = null,
    onInitialRouteApplied: () -> Unit = {},
    onActiveRouteChanged: (ProvisionalHomeRoute) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = requireNotNull(context.activityOrNull())
    val app = activity.applicationContext
    val scope = rememberCoroutineScope()
    val reportCurrentRoute by rememberUpdatedState(onActiveRouteChanged)
    var loaded by remember(activity) { mutableStateOf<CloudUiRuntime.Loaded?>(null) }
    var entry by remember(activity) { mutableStateOf<CloudUiEntry?>(null) }
    var failed by remember(activity) { mutableStateOf(false) }
    var failurePersisted by remember(activity) { mutableStateOf(false) }
    var openingSlow by remember(activity) { mutableStateOf(false) }
    var nativeSessionInterrupted by remember(activity) { mutableStateOf(false) }
    var restartReady by remember(activity) { mutableStateOf<String?>(null) }
    var restartRequested by remember(activity) { mutableStateOf<String?>(null) }

    // A slow filesystem/ART call is not a failure; keep the ordinary waiting presentation.
    LaunchedEffect(remoteConfirmed && loaded == null && !failed && restartReady == null) {
        openingSlow = false
        if (remoteConfirmed && loaded == null && !failed && restartReady == null) {
            delay(15_000)
            openingSlow = true
            AppLogStore.warn("cloud", "A abertura da interface verificada está demorando")
        }
    }

    fun persistFailure(revisionId: String) {
        failurePersisted = CloudUiRuntime.failurePersisted(revisionId)
        if (failurePersisted) return
        scope.launch(Dispatchers.IO) {
            try {
                CloudUpdateCoordinator.reportFailedForNextLaunch(app, revisionId)
                // Remember the durable result before crossing cancellable UI scopes.
                CloudUiRuntime.markFailurePersisted(revisionId)
                withContext(Dispatchers.Main) { failurePersisted = true }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Disk full/I/O errors must leave a normal close path, not crash or
                // kill the process before its recovery pointer was safely written.
                AppLogStore.error("cloud", "Não foi possível salvar a recuperação da interface", error)
            }
        }
    }

    fun postActivationFailure(revisionId: String, error: Throwable) {
        AppLogStore.error("cloud", "Falha ao iniciar a interface verificada", error)
        CloudUiRuntime.failed(revisionId)
        failed = true
        persistFailure(revisionId)
    }

    // This is mounted only after the license gate has made an essential verified
    // generation available. No individual screen refreshes or downloads a module.
    LaunchedEffect(activity, remoteConfirmed && loaded == null && !failed, restartRequested) {
        if (!remoteConfirmed || loaded != null || failed) {
            restartReady = null
            return@LaunchedEffect
        }
        val current = CloudUpdateCoordinator.activeRevision(app)
        if (current != null && activity is com.example.MainActivity && !CloudUiRuntime.hasDrawn &&
            !CloudUiRuntime.isFailed(current.revisionId) && CloudUpdateCoordinator.stagedFirst(current.revisionId)) {
            if (restartRequested != current.revisionId) {
                if (com.example.InstallRestartActivity.canOfferRestart(activity, current.revisionId)) {
                    restartReady = current.revisionId
                    AppLogStore.diagnostic("startup", "CloudUiHost.reopen", "Instalação verificada; aguardando reabertura")
                    return@LaunchedEffect
                }
            } else {
                restartReady = null
                AppLogStore.diagnostic("startup", "CloudUiHost.reopen", "Reabertura solicitada pelo usuário")
                com.example.InstallRestartActivity.tryRestart(activity, current.revisionId)
            }
        }
        restartReady = null
        if (current != null && CloudUiRuntime.isFailed(current.revisionId)) {
            failed = true
            // A previous Activity may have closed before disk recovery finished.
            persistFailure(current.revisionId)
            return@LaunchedEffect
        }
        val loadStarted = android.os.SystemClock.elapsedRealtime()
        AppLogStore.diagnostic("startup", "CloudUiHost.load", "Carregamento local iniciado")
        try {
            loaded = withContext(Dispatchers.IO) {
                var revision = requireNotNull(CloudUpdateCoordinator.activeRevision(app))
                try {
                    CloudUiRuntime.load(app, revision)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (stale: CloudStaleSession) {
                    // Losing a KEY lease is not an invalid signed revision.
                    // Do not roll back or mark otherwise good artifacts rejected.
                    throw stale
                } catch (error: Exception) {
                    // Lease loss must not reject an otherwise healthy artifact, including
                    // when a constructor fails concurrently with revocation.
                    CloudUiRuntime.requireActiveLease(app, revision.revisionId)
                    AppLogStore.error("cloud", "Falha ao carregar a interface verificada", error)
                    if (CloudUiRuntime.requiresFreshProcess(revision.revisionId)) throw CloudNativeProcessRecovery(revision.revisionId,error)
                    if (!CloudUpdateCoordinator.reportLoadFailed(app, revision.revisionId, "load")) throw error
                    revision = requireNotNull(CloudUpdateCoordinator.activeRevision(app))
                    CloudUiRuntime.load(app, revision)
                } catch (error: LinkageError) {
                    CloudUiRuntime.requireActiveLease(app, revision.revisionId)
                    AppLogStore.error("cloud", "Dependência da interface incompatível", error)
                    if (CloudUiRuntime.requiresFreshProcess(revision.revisionId)) throw CloudNativeProcessRecovery(revision.revisionId,error)
                    if (!CloudUpdateCoordinator.reportLoadFailed(app, revision.revisionId, "link")) throw error
                    revision = requireNotNull(CloudUpdateCoordinator.activeRevision(app))
                    CloudUiRuntime.load(app, revision)
                }
            }
            AppLogStore.diagnostic("startup", "CloudUiHost.load", "Carregamento local concluído",
                android.os.SystemClock.elapsedRealtime() - loadStarted)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CloudStaleSession) {
            // The license gate independently reports session expiry/revocation.
            // Close safely and use a fresh process if partially initialized JNI
            // may be present, but leave the verified revision intact.
            nativeSessionInterrupted = true
            failed = true
        } catch (error: CloudNativeProcessRecovery) {
            postActivationFailure(error.revisionId, error)
        } catch (error: Exception) {
            val revision = CloudUpdateCoordinator.activeRevision(app)
            if (revision != null && CloudUiRuntime.requiresFreshProcess(revision.revisionId)) {
                postActivationFailure(revision.revisionId, error)
            }
            AppLogStore.error("cloud", "Interface verificada indisponível", error)
            failed = true
        } catch (error: LinkageError) {
            val revision = CloudUpdateCoordinator.activeRevision(app)
            if (revision != null && CloudUiRuntime.requiresFreshProcess(revision.revisionId)) {
                postActivationFailure(revision.revisionId, error)
            }
            AppLogStore.error("cloud", "Interface verificada incompatível", error)
            failed = true
        }
    }

    val module = loaded
    when {
        failed -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.cloud_ui_unavailable))
                StartupLogCopy()
                TextButton(onClick = {
                    activity.finishAndRemoveTask()
                    // Explicit recovery action only, before any verified presentation draw
                    // and with no active or pending Game Space panel. Never interrupt a
                    // running game or perform routine process replacement for updates.
                    if ((failurePersisted || nativeSessionInterrupted) && !CloudUiRuntime.hasVerifiedPresentationDrawn &&
                        !com.zayon.optimize.overlay.OverlayService.c() &&
                        com.zayon.optimize.overlay.PanelAttempt.current == null) {
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }
                }) {
                    Text(stringResource(R.string.startup_close))
                }
            }
        }
        restartReady != null && remoteConfirmed -> com.example.license.CloudOpeningNotice(
            state = CloudUpdateCoordinator.state.value,
            onReopen = { restartRequested = restartReady },
            reopenEnabled = restartRequested != restartReady,
            onRetry = {}
        )
        module == null && waitingPresentation != null -> waitingPresentation()
        module == null || (!remoteConfirmed && entry == null) -> Box(
            Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = colorResource(R.color.zy_accent))
                if (openingSlow) {
                    // No new host resource ID: existing OB asset mappings are unchanged.
                    Text(if (context.resources.configuration.locales[0].language == "pt")
                        "A abertura da interface está demorando mais que o esperado."
                    else "Opening the interface is taking longer than expected.")
                    TextButton(onClick = { activity.finish() }) {
                        Text(stringResource(R.string.startup_close))
                    }
                }
            }
        }
        else -> AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                fun failAfterInstantiation(error: Throwable): View {
                    postActivationFailure(module.revisionId, error)
                    return View(activity)
                }

                try {
                    val viewStarted = android.os.SystemClock.elapsedRealtime()
                    AppLogStore.diagnostic("startup", "CloudUiHost.createView", "Construção local da interface iniciada")
                    val instance = module.entry.getDeclaredConstructor().newInstance()
                    entry = instance
                    instance.update(remoteConfirmed)
                    val handedOff = handoffProvisionalRoute(instance, remoteConfirmed, initialRoute)
                    if (remoteConfirmed && instance is CloudUiNavigation) {
                        instance.observeRoute { route ->
                            // Preserve where the user was if a genuine new
                            // revision re-enters the provisional presentation.
                            if (CloudUpdateCoordinator.activeRevision(app)?.revisionId == module.revisionId)
                                reportCurrentRoute(route)
                        }
                    }
                    instance.createView(activity, object : CloudUiReadyCallback {
                        private fun current() =
                            CloudUpdateCoordinator.activeRevision(app)?.revisionId == module.revisionId

                        override fun onFirstHomeDraw() {
                            // A real Home draw is the health marker, not a
                            // loaded JAR, a hidden tab or another route.
                            if (!current()) return
                            if (!CloudUiRuntime.hasDrawn) AppLogStore.diagnostic("startup", "CloudUiHost.firstDraw", "Primeiro desenho da Home confirmado",
                                android.os.SystemClock.elapsedRealtime() - viewStarted)
                            CloudUiRuntime.drawn()
                            scope.launch(Dispatchers.IO) {
                                if (current() && !CloudUiRuntime.hadNativeFailure(module.revisionId))
                                    CloudUpdateCoordinator.reportHealthy(app, module.revisionId)
                            }
                        }

                        override fun onFirstVerifiedPresentationDraw(route: ProvisionalHomeRoute) {
                            if (current()) CloudUiRuntime.presentationDrawn(route)
                        }
                    }).also { if (handedOff) onInitialRouteApplied() }
                } catch (error: Exception) {
                    failAfterInstantiation(error)
                } catch (error: LinkageError) {
                    failAfterInstantiation(error)
                }
            },
            onReset = null,
            onRelease = {
                try { entry?.dispose() }
                catch (error: Exception) { postActivationFailure(module.revisionId, error) }
                catch (error: LinkageError) { postActivationFailure(module.revisionId, error) }
                finally { entry = null }
            },
            update = {
                try { entry?.update(remoteConfirmed) }
                catch (error: Exception) { postActivationFailure(module.revisionId, error) }
                catch (error: LinkageError) { postActivationFailure(module.revisionId, error) }
            }
        )
    }
}


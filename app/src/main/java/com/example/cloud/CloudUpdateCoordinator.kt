package com.example.cloud

import android.content.Context
import com.example.BuildConfig
import com.example.cloud.security.PostKeySecurity
import com.example.data.logs.AppLogStore
import com.example.license.CommercialAccess
import com.example.license.CommercialDecision
import com.example.license.GameSpaceSession
import com.example.license.LicenseClient
import com.example.license.LicenseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.Channel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.os.SystemClock
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/** One application-process coordinator, independent of Activities/navigation.
 * Verified blobs and partials survive process exit; grants remain in memory.
 * Every transfer and pointer transition is scoped to a current online KEY result. */
object CloudUpdateCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val negotiatedNetwork = java.util.concurrent.locks.ReentrantLock()
    private val mutableState = MutableStateFlow(CloudUpdateState())
    val state = mutableState.asStateFlow()
    private val confirmedSession = MutableStateFlow<LicenseClient.GrantDeadline?>(null)
    internal val definitiveSession = confirmedSession.asStateFlow()
    private data class Lease(val key: String, val revision: Long, @Volatile var generation: Long,
                             @Volatile var deadline: LicenseClient.GrantDeadline)
    private data class Local(val base: CloudBase, val store: CloudStore)
    @Volatile private var lease: Lease? = null
    @Volatile private var local: Local? = null
    @Volatile private var pinned: CloudActiveRevision? = null
    @Volatile private var verifiedStage = false
    @Volatile private var retainedUntil: LicenseClient.GrantDeadline? = null
    private var retentionTimer: Job? = null
    private var stage8Ready: Boolean
        get() = verifiedStage && (retainedUntil?.remainingMs() ?: Long.MAX_VALUE) > 0L
        set(value) {
            verifiedStage = value
            retainedUntil = null
            retentionTimer?.cancel()
            retentionTimer = null
        }
    @Volatile private var presentationRevision: String? = null
    @Volatile private var needsSession = false
    private var job: Job? = null
    private var queued: CloudOffer? = null
    private var retryQueued = false
    private var manualRetryQueued = false
    private val wake = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var signalOffer: CloudOffer? = null
    @Volatile private var revisionChangeHint: String? = null
    private var signalJob: Job? = null
    private val liveWake = Channel<Unit>(Channel.CONFLATED)
    private val liveSocket = CloudLiveSocket { liveWake.trySend(Unit) }
    private const val LOCAL_INTEGRITY_MS = 60_000L
    private const val FALLBACK_SIGNAL_MS = CloudLiveTiming.FALLBACK_SIGNAL_MS
    private const val HEALTHY_CATCHUP_MS = CloudLiveTiming.HEALTHY_CATCHUP_MS

    private fun local(context: Context): Local {
        local?.let { return it }
        synchronized(lock) {
            local?.let { return it }
            val base = CloudBase(BuildConfig.CLOUD_HOST_CONTRACT, BuildConfig.VERSION_CODE, LicenseClient.apkSha256(context))
            require(SHA256.matches(base.host) && SHA256.matches(base.apk))
            // A new physical OB has its own compatible activation state; sharing
            // old pointer metadata across a different APK is not allowed.
            // These dedicated directories contain only derived, process-local
            // cloud code/resources. No previous process may have loaded them
            // through this singleton. Clear stale plaintext before any KEY.
            val codeCache = context.codeCacheDir.canonicalFile
            listOf("cloud-ui", "cloud-security", "cloud-runtime").forEach { name ->
                val old = File(codeCache, name)
                if (!CloudStore.deleteRuntimeTree(old)) throw CloudStorageUnavailable()
            }
            val cloudRoot = File(context.filesDir.canonicalFile, "cloud")
            if (cloudRoot.canonicalFile != cloudRoot.absoluteFile) throw CloudStorageUnavailable()
            if (!runCatching { CloudStore.pruneLegacyPlaintextCaches(cloudRoot, base.apk) }.getOrDefault(false))
                AppLogStore.warn("cloud", "Não foi possível limpar todos os artefatos locais de OBs antigas")
            return Local(base, CloudStore(File(cloudRoot, base.apk), base,
                requireTouchFreeFeatures = true, requireSecurityStage = true, requireDownloadProof = true,
                requireLivePresentation = true, requireEncryption = true,
                runtimeRoot = File(codeCache, "cloud-runtime"))).also { local = it }
        }
    }

    internal fun requestFields(context: Context, body: JSONObject) {
        // Cloud optional metadata must never turn a valid activation into an error.
        runCatching {
            val local = local(context)
            body.put("cloudHostContract", local.base.host)
            body.put("cloudCurrentRevision", local.store.advertisedId(pinned?.revisionId))
        }.onFailure { AppLogStore.warn("cloud", "Não foi possível consultar a revisão local") }
    }

    internal fun keyFingerprint(key: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun valid(captured: Lease): Boolean {
        val now = lease
        return now === captured && captured.deadline.remainingMs() > 0 &&
            GameSpaceSession.revision() == captured.revision
    }

    private fun checkStoredKey(context: Context, captured: Lease) {
        val saved = LicenseStorage.snapshot(context)
        if (lease !== captured || !valid(captured) || saved == null || saved.key != captured.key ||
            saved.generation != captured.generation) throw CloudStaleSession()
    }

    // Only the application IO scope enters this lock for durable pointer moves.
    // Auth acceptance and retry queueing also run off-main and cannot interleave
    // a newer lease with a stale candidate activation.
    private fun <T> transition(context: Context, captured: Lease, block: () -> T): T = synchronized(lock) {
        checkStoredKey(context,captured)
        block()
    }

    private fun clearPresentation() {
        presentationRevision = null
        CloudLivePresentation.clear()
    }

    /** Called only from the existing successful license path, after signed
     * grant and installation integrity passed. No extra activation or KEY check. */
    suspend fun acceptAuthorization(context: Context, result: LicenseClient.ActivationResult, revision: Long): Boolean =
        withContext(Dispatchers.IO) {
            val deadline = result.grant ?: return@withContext false
            if (!result.success || result.commercialAccess != CommercialAccess.ACTIVE || deadline.remainingMs() <= 0 || GameSpaceSession.revision() != revision)
                return@withContext false
            val app = context.applicationContext
            val saved = LicenseStorage.snapshot(app) ?: return@withContext false
            val key = saved.key
            if (result.cloudKeyFingerprint != keyFingerprint(key) || GameSpaceSession.revision() != revision ||
                deadline.remainingMs() <= 0) return@withContext false
            synchronized(lock) {
                if (GameSpaceSession.revision() != revision || deadline.remainingMs() <= 0 ||
                    LicenseStorage.snapshot(app) != saved) return@withContext false
                val previous = lease
                val retain = !deadline.provisional && CloudSignalPolicy.retainPinnedStage(stage8Ready, pinned != null,
                    !needsSession && previous?.let(::valid) == true,
                    previous != null && GameSpaceSession.ownsCurrent(previous.deadline, revision) &&
                        CloudSignalPolicy.continuousRenewal(previous.generation, saved.generation,
                            previous.key == key, previous.revision == revision))
                val nextLease = Lease(key, revision, saved.generation, deadline)
                val cacheKey = result.cloud?.cacheKey
                listOfNotNull(queued?.cacheKey,signalOffer?.cacheKey).forEach {
                    if (it !== cacheKey) it.clear()
                }
                // Carry-over is confined to authenticated objects of the
                // process-pinned revision and its original proof interval.
                val until = if (retain) retainedUntil ?: previous?.deadline else null
                val retainedModules = if (until != null && until.remainingMs() > 0L)
                    pinned?.let { active -> local?.store?.authorizedManifest(active.revisionId)?.retainedObjects()?.toSet() }
                    else null
                val retainedPolicy: ((CloudModule) -> Boolean)? = if (until != null && retainedModules != null)
                    { module -> until.remainingMs() > 0L && module in retainedModules } else null
                val continuous = local?.store?.authorize(cacheKey, { valid(nextLease) },
                    retainProduct = retainedPolicy != null, retainOnly = retainedPolicy) == true
                if (continuous && until != null) {
                    // A renewal cannot extend Stage8 until its own confirmation.
                    // Even several interrupted renewals keep the original bound.
                    retainedUntil = until
                    retentionTimer?.cancel()
                    retentionTimer = scope.launch {
                        while (true) {
                            val left = until.remainingMs()
                            if (left <= 0L) break
                            delay(minOf(left, 30_000L))
                        }
                        synchronized(lock) {
                            if (lease === nextLease && retainedUntil === until) {
                                stage8Ready = false
                                clearPresentation()
                                liveSocket.stop()
                                mutableState.value = pausedState(app, "Você pode continuar agora ou na próxima abertura.")
                            }
                        }
                    }
                } else {
                    stage8Ready = false
                    clearPresentation()
                }
                lease = nextLease
                confirmedSession.value = null
                needsSession = false
                val ready = pinned.takeIf { stage8Ready }
                // An accepted KEY starts cloud confirmation, not necessarily a download.
                // Cache presence below is presentation-only; Stage8 still decides access.
                mutableState.value = if (ready != null) CloudUpdateState(active = ready)
                    else CloudUpdateState(busy = true, cachedValidation = cachedStartupHint(result.cloud?.revision))
                queued = result.cloud ?: CloudOffer("unavailable",null,null,null)
                signalOffer = queued?.takeIf { it.grant != null }
                revisionChangeHint = null
                wake.trySend(Unit)
                startLocked(app)
                startSignalLocked(app)
                liveWake.trySend(Unit)
            }
            true
        }

    /** A verified commercial suspension never grants a cloud lease, even when
     * the exact process-pinned revision remains on disk/in memory for renewal. */
    suspend fun suspendAuthorization(context: Context, result: LicenseClient.ActivationResult,
                                     revision: Long): Boolean = withContext(Dispatchers.IO) {
        val deadline = result.grant ?: return@withContext false
        val saved = LicenseStorage.snapshot(context.applicationContext) ?: return@withContext false
        if (!result.success || result.commercialAccess == CommercialAccess.ACTIVE ||
            result.cloudKeyFingerprint != keyFingerprint(saved.key) || deadline.remainingMs() <= 0 ||
            GameSpaceSession.revision() != revision) return@withContext false
        synchronized(lock) {
            if (GameSpaceSession.revision() != revision ||
                LicenseStorage.snapshot(context.applicationContext) != saved) return@withContext false
            suspendLocked()
        }
        CloudProgressNotification(context.applicationContext).clear()
        true
    }

    internal fun ownsDefinitive(deadline: LicenseClient.GrantDeadline, revision: Long): Boolean {
        val current = lease ?: return false
        return current.deadline === deadline && current.revision == revision && valid(current) &&
            stage8Ready && confirmedSession.value === deadline && !deadline.provisional
    }

    internal fun renewNegotiated(context: Context, previous: LicenseClient.GrantDeadline): LicenseClient.ActivationResult {
        if(!negotiatedNetwork.tryLock()) return LicenseClient.ActivationResult(false,"Atualização em andamento",temporary=true)
        return try { renewNegotiatedLocked(context,previous) }
        finally { negotiatedNetwork.unlock();liveWake.trySend(Unit) }
    }

    private fun renewNegotiatedLocked(context: Context, previous: LicenseClient.GrantDeadline): LicenseClient.ActivationResult {
        val captured = synchronized(lock) {
            val current = lease ?: return LicenseClient.ActivationResult(false,"Sessão indisponível",temporary=true)
            if (!ownsDefinitive(previous,current.revision) || job?.isActive == true)
                return LicenseClient.ActivationResult(false,"Sessão ainda em preparação",temporary=true)
            current
        }
        val offer = signalOffer ?: return LicenseClient.ActivationResult(false,"Autorização indisponível",temporary=true)
        if (!offer.matchesSession(requireNotNull(previous.session))) return LicenseClient.ActivationResult(false,"Sessão mudou",temporary=true)
        return try {
            val renewed = CloudTransport.renewSession(offer,validSession = {
                valid(captured) && ownsDefinitive(previous,captured.revision) &&
                    com.example.license.ProcessForegroundEntries.isForeground()
            })
            val result = LicenseClient.verifiedNegotiatedRenewal(context,captured.key,renewed,previous)
                ?: return LicenseClient.ActivationResult(false,"Renovação ainda não confirmada",temporary=true)
            val deadline = requireNotNull(result.grant)
            val signed = requireNotNull(renewed.sessionToken)
            synchronized(lock) {
                if (!ownsDefinitive(previous,captured.revision) || signalOffer !== offer ||
                    !com.example.license.ProcessForegroundEntries.isForeground()) throw CloudStaleSession()
                val saved = LicenseStorage.snapshot(context) ?: throw CloudStaleSession()
                if (saved.generation != captured.generation || saved.key != captured.key ||
                    !LicenseStorage.updateGrantIfCurrent(context,saved,signed) { valid(captured) && captured.deadline === previous }) throw CloudStaleSession()
                val next = LicenseStorage.snapshot(context) ?: throw CloudStaleSession()
                captured.generation = next.generation
                captured.deadline = deadline
                signalOffer = renewed
                confirmedSession.value = deadline
                liveWake.trySend(Unit)
            }
            result
        } catch (failure: CloudHttpError) {
            if(failure.status==409 && failure.code=="CLOUD_REVISION_CHANGED") synchronized(lock) {
                if(lease===captured && captured.deadline===previous && signalOffer===offer && valid(captured)) {
                    // The authenticated server said the head actually changed.
                    // Fetch precisely that change even if its push was delayed.
                    revisionChangeHint=offer.grant
                    liveWake.trySend(Unit)
                }
            }
            val denied = CloudSignalPolicy.definitiveSessionDenied(failure.status,failure.code) ||
                (failure.status == 401 && failure.code == "DOWNLOAD_GRANT_EXPIRED")
            val currentDenial = if(denied) synchronized(lock) {
                if(lease !== captured || captured.deadline !== previous || signalOffer !== offer || !valid(captured)) false
                else {
                    LicenseClient.invalidateCloudSession(context,captured.key,captured.revision,captured.generation)
                    if(lease===captured) suspendLocked()
                    true
                }
            } else false
            LicenseClient.ActivationResult(false,"Renovação da sessão não confirmada",rejected=currentDenial,temporary=!currentDenial)
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            LicenseClient.ActivationResult(false,"Renovação temporariamente indisponível",temporary=true)
        }
    }

    private fun suspendLocked() {
        lease = null
        confirmedSession.value = null
        local?.store?.clearAuthorization()
        stage8Ready = false
        clearPresentation()
        liveSocket.stop()
        liveWake.trySend(Unit)
        needsSession = true
        queued?.cacheKey?.clear()
        signalOffer?.cacheKey?.clear()
        queued = null
        signalOffer = null
        revisionChangeHint = null
        retryQueued = false
        manualRetryQueued = false
        wake.trySend(Unit) // Interrupt stale recovery backoff; validity checks stop transfer.
        mutableState.value = CloudUpdateState()
    }

    /** Only remove a lease belonging to the revision invalidated by a typed
     * protected denial. A later accepted signed authorization must survive. */
    fun suspendForCommercialRecheck(expectedRevision: Long) {
        synchronized(lock) {
            if (GameSpaceSession.revision() == expectedRevision && lease?.revision != expectedRevision)
                suspendLocked()
        }
    }

    private fun publishState(captured: Lease, next: CloudUpdateState) {
        synchronized(lock) {
            if (!valid(captured)) throw CloudStaleSession()
            mutableState.value = if (stage8Ready && !needsSession) next else next.copy(active = null)
        }
    }

    private fun commercialDenied(context: Context, captured: Lease, failure: CloudHttpError): Boolean {
        if (!CommercialDecision.needsFreshVerification(failure.status, failure.code)) return false
        synchronized(lock) {
            if (!valid(captured)) return false
            if (!LicenseClient.requireCommercialRevalidation(context, captured.key, captured.revision,
                    captured.generation, captured.deadline)) return false
            // The captured lease is still the current lease under this lock,
            // even if the exact existing game is temporarily retained.
            suspendLocked()
        }
        CloudProgressNotification(context.applicationContext).clear()
        return true
    }

    fun retry(context: Context): Boolean {
        if (needsSession || lease?.let(::valid) != true) return false
        val app = context.applicationContext
        scope.launch {
            synchronized(lock) {
                if (needsSession || lease?.let(::valid) != true) return@synchronized
                val existing = signalOffer?.takeIf { it.status == "available" && it.grant != null }
                if (existing != null) queued = existing
                retryQueued = true
                manualRetryQueued = true
                wake.trySend(Unit)
                startLocked(app)
            }
        }
        return true
    }

    private fun cachedStartupHint(revision: String?, allowHeld: Boolean = false): Boolean =
        runCatching { local?.store?.hasReadyStartupRevision(revision, allowHeld) == true }
            .getOrDefault(false)

    private fun transferState(progress: CloudTransferProgress, busy: Boolean, message: String = "") =
        cloudTransferState(pinned.takeIf { stage8Ready }, progress, busy, message)

    private fun pausedState(context: Context, message: String, retrying: Boolean = false,
                            hasFailure: Boolean = false): CloudUpdateState {
        val active = pinned.takeIf { stage8Ready }
        // A transient cloud failure must not turn already-installed components
        // into a fictitious paused download. Preserve the cache hint without
        // exposing Home before the normal authorization/integrity checks.
        if (active == null && cachedStartupHint(signalOffer?.revision)) {
            return CloudUpdateState(busy = retrying, message = message, cachedValidation = true, hasFailure = hasFailure)
        }
        val retained = runCatching { local(context).store.retainedTransferProgress() }.getOrNull()
        return retained?.let {
            val state = transferState(it, false, message)
            if (state.cachedValidation && active == null) state.copy(busy = retrying, hasFailure = hasFailure)
            else state.copy(hasFailure = hasFailure)
        } ?: CloudUpdateState(active = active, busy = retrying, message = message, hasFailure = hasFailure)
    }

    private data class Task(val auth: Lease, val offer: CloudOffer?, val retry: Boolean, val manual: Boolean)
    private fun startLocked(context: Context) {
        if (job?.isActive == true) return
        job = scope.launch {
            var attempts = 0
            var retryOwner: Lease? = null
            while (true) {
                val task = synchronized(lock) {
                    val auth = lease
                    val offer = queued
                    val retry = retryQueued
                    val manual = manualRetryQueued
                    queued = null
                    retryQueued = false
                    manualRetryQueued = false
                    if (auth == null || (offer == null && !retry)) { job = null; liveWake.trySend(Unit); null }
                    else Task(auth, offer, retry, manual)
                } ?: return@launch
                val (captured, initial, retry, manual) = task
                if (!valid(captured)) continue
                if (retryOwner !== captured || manual) {
                    attempts = 0
                    retryOwner = captured
                }
                try {
                    runUpdate(context, captured, initial, retry, manual)
                    attempts = 0
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: CloudStaleSession) {
                    attempts = 0
                    // A replacement authorization already queued its own task.
                    // Never overwrite that session's state with a stale verdict.
                    if (lease === captured) {
                        synchronized(lock) {
                            if (lease === captured) {
                                needsSession = true
                                stage8Ready = false
                                local?.store?.clearAuthorization()
                                signalOffer?.cacheKey?.clear()
                                queued?.cacheKey?.clear()
                                signalOffer = null
                                queued = null
                                clearPresentation()
                                liveSocket.stop()
                                mutableState.value = pausedState(context, "").copy(active = null)
                            }
                        }
                    }
                } catch (failure: VerifiedArtifactMismatch) {
                    blockMeasuredArtifact(context,captured,signalOffer ?: initial,failure)
                    continue
                } catch (failure: Exception) {
                    if (!valid(captured)) continue
                    if (failure is CloudHttpError && commercialDenied(context, captured, failure)) continue
                    if (failure is CloudHttpError && CloudSignalPolicy.definitiveSessionDenied(failure.status,failure.code)) {
                        // Includes catalog/engine preparation before the inner transfer
                        // catch. Never revoke a replacement authorization.
                        val suspended = synchronized(lock) {
                            if (!valid(captured)) false else {
                                LicenseClient.invalidateCloudSession(context,captured.key,captured.revision,captured.generation)
                                if (lease === captured) {
                                    suspendLocked()
                                    true
                                } else false
                            }
                        }
                        if (suspended) CloudProgressNotification(context.applicationContext).clear()
                        continue
                    }
                    if (failure is CloudIntegrityError && stage8Ready && pinned != null &&
                        !verifyRetainedUiAfterCandidateFailure(context,captured,local(context).store)) {
                        synchronized(lock) {
                            if (valid(captured)) { stage8Ready = false; clearPresentation(); liveSocket.stop() }
                        }
                    }
                    AppLogStore.warn("cloud", "Atualização interrompida: ${failure.javaClass.simpleName}")
                    val plan = CloudRecoveryPolicy.retry(failure, ++attempts)
                    // Keep actual persisted byte counts across connection errors.
                    // A user-requested retry or a newer signed authorization can
                    // skip the backoff without spawning a second downloader.
                    val wait = synchronized(lock) {
                        if (!valid(captured)) false else {
                            val display = pausedState(context, CloudRecoveryPolicy.waitingMessage(failure, plan),
                                retrying = plan != null, hasFailure = true)
                            mutableState.value = if (stage8Ready && !needsSession) display else display.copy(active = null)
                            if (plan == null || queued != null || retryQueued) false else {
                                while (wake.tryReceive().isSuccess) { /* drain older requests */ }
                                true
                            }
                        }
                    }
                    if (wait && plan != null) withTimeoutOrNull(plan.delayMs) { wake.receive() }
                    if (plan != null) synchronized(lock) {
                        if (valid(captured) && queued == null && !retryQueued) {
                            val existing = signalOffer?.takeIf {
                                !plan.refreshOffer && it.grant != null && it.downloadRemainingMs() > 0L &&
                                    (it.status == "available" || it.acknowledgedRevision() != null)
                            }
                            if (existing != null) queued = existing else retryQueued = true
                        }
                    }
                }
            }
        }
    }

    private fun startSignalLocked(context: Context) {
        if (signalJob?.isActive == true) return
        signalJob = scope.launch {
            val lifecycle = withContext(Dispatchers.Main) { ProcessLifecycleOwner.get().lifecycle }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) liveSocket.stop()
                liveWake.trySend(Unit)
            }
            withContext(Dispatchers.Main) { lifecycle.addObserver(observer) }
            var lastIntegrity = 0L
            var lastSignal = SystemClock.elapsedRealtime()
            var signalRetryAt = 0L
            var signalFailures = 0
            var signalRetryPending = false
            var expiryAttemptedFor: String? = null
            var trackedGrant: String? = null
            var connectionStartedForEntry = false
            var backupBudget = NegotiatedBackupBudget(SystemClock.elapsedRealtime())
            var lastSignalFailure: String? = null
            fun reportSignalFailure(failure: String) {
                if (lastSignalFailure != failure) AppLogStore.warn("cloud", failure)
                lastSignalFailure = failure
            }
            try {
                while (true) {
                    val foreground = withContext(Dispatchers.Main) {
                        lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    }
                    val capture = synchronized(lock) {
                        val auth = lease
                        if (auth == null || !valid(auth) || needsSession) {
                            local?.store?.clearAuthorization()
                            signalOffer?.cacheKey?.clear()
                            queued?.cacheKey?.clear()
                            signalOffer = null
                            queued = null
                            clearPresentation()
                            null
                        } else if (!foreground || !stage8Ready) null
                        else signalOffer?.let { auth to it }
                    }
                    if (capture == null) {
                        connectionStartedForEntry = false
                        liveSocket.stop()
                        withTimeoutOrNull(LOCAL_INTEGRITY_MS) { liveWake.receive() }
                        continue
                    }
                    val (auth,current) = capture
                    val negotiated = current.sessionProtocol == com.example.license.SessionLeaseContract.VERSION
                    val liveDenial = liveSocket.takeDenial(current)
                    if (liveDenial != null && negotiated && valid(auth)) {
                        LicenseClient.invalidateCloudSession(context,auth.key,auth.revision,auth.generation)
                        synchronized(lock) { if (lease === auth) suspendLocked() }
                        continue
                    }
                    if (trackedGrant != current.grant) {
                        connectionStartedForEntry = false
                        trackedGrant = current.grant
                        signalRetryAt = 0L; signalFailures = 0; signalRetryPending = false
                    }
                    val now = SystemClock.elapsedRealtime()
                    val jobRunning = synchronized(lock) { job?.isActive == true }
                    var networkAttempt = false
                    var actualUpdateAttempt = false
                    fun retrySignal() {
                        if (!networkAttempt) return
                        signalRetryPending = !negotiated || actualUpdateAttempt
                        signalRetryAt = SystemClock.elapsedRealtime() + if(negotiated) CloudLiveTiming.SESSION_FALLBACK_MS else CloudLiveTiming.retryDelay(++signalFailures)
                    }
                    try {
                        // ProcessLifecycleOwner may stop after capture; check again
                        // before opening a periodic connection or sending a signal.
                        if (!com.example.license.ProcessForegroundEntries.isForeground()) {
                            liveSocket.stop()
                            continue
                        }
                        if (!negotiated) liveSocket.ensure(current)
                        else if (!connectionStartedForEntry) {
                            // An actual open/return or changed confirmed grant is
                            // not a periodic retry. Its one handshake is required.
                            connectionStartedForEntry = true
                            backupBudget = NegotiatedBackupBudget(now)
                            liveSocket.ensure(current)
                        } else if (backupBudget.due(now,liveSocket.isHealthy(),foreground) == NegotiatedBackupBudget.Action.RECONNECT) {
                            if(liveSocket.ensure(current)) backupBudget.record(now,NegotiatedBackupBudget.Action.RECONNECT)
                        }
                        if (!com.example.license.ProcessForegroundEntries.isForeground()) {
                            liveSocket.stop()
                            continue
                        }
                        if (!valid(auth)) { liveSocket.stop(); throw CloudStaleSession() }
                        if (!negotiated && (now - lastIntegrity >= LOCAL_INTEGRITY_MS || lastIntegrity == 0L)) {
                            lastIntegrity = now
                            val pinnedId = pinned?.revisionId
                            if (pinnedId != null) {
                                val local = local(context)
                                val activeManifest = local.store.authorizedManifest(pinnedId) ?: throw CloudIntegrityError()
                                PostKeySecurity.verify(context,activeManifest,local.store,{ valid(auth) },allModules = true)
                                presentationRevision?.takeIf { it != pinnedId }?.let { id ->
                                    val liveManifest = local.store.authorizedManifest(id) ?: throw CloudIntegrityError()
                                    val actualLabels = readPresentation(liveManifest,local.store)
                                    synchronized(lock) {
                                        if (presentationRevision == id && actualLabels != CloudLivePresentation.labels.value)
                                            throw CloudIntegrityError()
                                    }
                                }
                            }
                        }
                        // Socket refreshes arriving during a transfer stay conflated
                        // until that job exits. Healthy minute checks never call /signal.
                        val networkNow = SystemClock.elapsedRealtime()
                        val expired = current.downloadRemainingMs() == 0L && expiryAttemptedFor != current.grant
                        val healthy = liveSocket.isHealthy()
                        val knownRevisionChange = negotiated && revisionChangeHint != null && revisionChangeHint==current.grant
                        val networkDue = if(negotiated) {
                            if(knownRevisionChange) CloudLiveTiming.negotiatedSignalDue(networkNow,lastSignal,true,true,jobRunning,signalRetryAt,foreground)
                            else if(healthy) CloudLiveTiming.negotiatedSignalDue(networkNow,lastSignal,true,
                                liveSocket.hasRefresh() || signalRetryPending,synchronized(lock) { job?.isActive == true },signalRetryAt,foreground)
                            else backupBudget.due(networkNow,false,foreground)==NegotiatedBackupBudget.Action.SIGNAL &&
                                !synchronized(lock) { job?.isActive == true } && networkNow>=signalRetryAt
                        }
                        else CloudLiveTiming.signalDue(networkNow,lastSignal,liveSocket.isHealthy(),
                            liveSocket.hasRefresh(),synchronized(lock) { job?.isActive == true },expired,signalRetryPending,signalRetryAt)
                        if (networkDue && com.example.license.ProcessForegroundEntries.isForeground()) {
                            if(negotiated && !negotiatedNetwork.tryLock()) {
                                withTimeoutOrNull(1000L){liveWake.receive()}
                                continue
                            }
                            try {
                            if(negotiated && !healthy && !knownRevisionChange) backupBudget.record(networkNow,NegotiatedBackupBudget.Action.SIGNAL)
                            lastSignal = networkNow
                            networkAttempt = true
                            val hadUpdate = liveSocket.consumeRefresh()
                            actualUpdateAttempt = knownRevisionChange || hadUpdate
                            if(knownRevisionChange && revisionChangeHint==current.grant) revisionChangeHint=null
                            if (expired) expiryAttemptedFor = current.grant
                            var renewed = false
                            val latest = try { CloudTransport.signal(current) } catch (failure: CloudHttpError) {
                                if (!negotiated && CloudSignalPolicy.renew(failure.status, failure.code)) {
                                    renewed = true
                                    renew(context, auth, foregroundOnly = true)
                                } else throw failure
                            }
                            if (!valid(auth)) continue
                            lastSignalFailure = null
                            signalRetryAt = 0L; signalFailures = 0; signalRetryPending = false
                            synchronized(lock) {
                                if (valid(auth) && lease === auth && signalOffer === current) {
                                    signalOffer = CloudSignalPolicy.next(current, latest, renewed)
                                    if ((latest.status == "available" ||
                                            (latest.status == "current" && latest.grant != null &&
                                                (latest.grant != current.grant || latest.revision != current.revision))) &&
                                        job?.isActive != true) {
                                        queued = latest
                                        startLocked(context)
                                    }
                                }
                            }
                            } finally { if(negotiated) negotiatedNetwork.unlock() }
                        }
                    } catch (_: CloudStaleSession) {
                        // A foreground-only renewal can pause between its two
                        // requests without invalidating the current signed lease.
                        // Resume the legacy catch-up on the next foreground entry.
                        if (!com.example.license.ProcessForegroundEntries.isForeground() && valid(auth)) {
                            expiryAttemptedFor = null
                            signalRetryPending = true
                            signalRetryAt = 0L
                            liveSocket.stop()
                        }
                        // Other cases: the captured lease is no longer current.
                    } catch (failure: VerifiedArtifactMismatch) {
                        blockMeasuredArtifact(context,auth,current,failure)
                        continue
                    } catch (_: CloudIntegrityError) {
                        if (networkAttempt) {
                            // Malformed network response is not evidence of damaged active bytes.
                            retrySignal()
                            reportSignalFailure("Resposta de atualização indisponível")
                        } else synchronized(lock) {
                            if (lease === auth && valid(auth)) {
                                stage8Ready = false
                                clearPresentation()
                                liveSocket.stop()
                                mutableState.value = CloudUpdateState(message = "Não foi possível confirmar os arquivos. Tente novamente.")
                                if (negotiated) queued = current else retryQueued = true
                                startLocked(context)
                            }
                        }
                    } catch (failure: CloudHttpError) {
                        if (lease === auth && signalOffer === current && commercialDenied(context, auth, failure)) continue
                        if (failure.status == 403 && failure.code in setOf("KEY_DENIED","SESSION_DENIED") && lease === auth && signalOffer === current) {
                            LicenseClient.invalidateCloudSession(context, auth.key, auth.revision, auth.generation)
                            synchronized(lock) { if (lease === auth) suspendLocked() }
                        }
                        if (failure.status in setOf(408,425,429) || failure.status >= 500) retrySignal()
                        reportSignalFailure("Consulta periódica de atualização indisponível: HTTP ${failure.status}")
                    } catch (failure: Exception) {
                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                        retrySignal()
                        reportSignalFailure("Consulta periódica de atualização falhou: ${failure.javaClass.simpleName}")
                    }
                    val after = SystemClock.elapsedRealtime()
                    val delayMs = if(negotiated) {
                        val healthyNow=liveSocket.isHealthy()
                        val revisionPending=revisionChangeHint!=null && revisionChangeHint==current.grant
                        val pendingEvent=liveSocket.hasRefresh() || signalRetryPending || revisionPending
                        val eventDelay=if((healthyNow || revisionPending) && pendingEvent && !jobRunning)
                            maxOf(CloudLiveTiming.EVENT_DEBOUNCE_MS-(after-lastSignal),signalRetryAt-after,1L) else Long.MAX_VALUE
                        val backupDelay=if(healthyNow) Long.MAX_VALUE else when(backupBudget.nextAction()) {
                            NegotiatedBackupBudget.Action.RECONNECT -> maxOf(backupBudget.delayUntilSlot(after),liveSocket.nextRetryDelay(after))
                            NegotiatedBackupBudget.Action.SIGNAL -> if(jobRunning) Long.MAX_VALUE else
                                maxOf(backupBudget.delayUntilSlot(after),signalRetryAt-after,1L)
                        }
                        minOf(eventDelay,backupDelay,auth.deadline.remainingMs().coerceAtLeast(1L))
                    } else {
                        val localDelay=(LOCAL_INTEGRITY_MS-(after-lastIntegrity)).coerceIn(1_000L,LOCAL_INTEGRITY_MS)
                        val signalInterval=if(liveSocket.isHealthy()) HEALTHY_CATCHUP_MS else FALLBACK_SIGNAL_MS
                        val fallbackDelay=if(jobRunning) FALLBACK_SIGNAL_MS else (signalInterval-(after-lastSignal)).coerceIn(1_000L,signalInterval)
                        val refreshDelay=CloudLiveTiming.pendingDelay(after,lastSignal,liveSocket.hasRefresh() || signalRetryPending,jobRunning,signalRetryAt)
                        val grantDelay=if(jobRunning || expiryAttemptedFor==current.grant) LOCAL_INTEGRITY_MS else current.downloadRemainingMs().coerceIn(1_000L,LOCAL_INTEGRITY_MS)
                        val socketDelay=if(current.downloadRemainingMs()==0L) LOCAL_INTEGRITY_MS else liveSocket.nextRetryDelay(after)
                        minOf(localDelay,fallbackDelay,refreshDelay,grantDelay,socketDelay,auth.deadline.remainingMs().coerceAtLeast(1_000L))
                    }
                    withTimeoutOrNull(delayMs) { liveWake.receive() }
                }
            } finally {
                liveSocket.stop()
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { lifecycle.removeObserver(observer) }
            }
        }
    }

    private fun renew(context: Context, captured: Lease, foregroundOnly: Boolean = false): CloudOffer =
        try {
            if (captured.deadline.session != null) throw CloudHttpError(409,"SESSION_REVALIDATION_REQUIRED")
            LicenseClient.renewCloudManifest(context, captured.key, captured.revision, captured.generation,
                mayRequest = { !foregroundOnly || com.example.license.ProcessForegroundEntries.isForeground() }) {
                valid(captured)
            }
        } catch (_: org.json.JSONException) {
            // A malformed/empty response cannot authorize a revision. Treat it
            // as a missing offer for bounded recovery, not a completed download.
            throw CloudAwaitingOffer()
        }

    private fun blockMeasuredArtifact(context: Context,captured: Lease,offer: CloudOffer?,failure: VerifiedArtifactMismatch) {
        val token = synchronized(lock) {
            if (lease !== captured || !valid(captured)) return
            val saved = LicenseStorage.snapshot(context)
            val historical = offer?.sessionToken ?: saved?.grant
            stage8Ready = false
            confirmedSession.value = null
            LicenseClient.invalidateIntegritySession(context)
            if (lease === captured) suspendLocked()
            historical
        }
        AppLogStore.critical("integrity","SHA de arquivo verificado divergente; sessão bloqueada")
        // Never wait on network before local denial. A historical report is
        // signed with the existing identity, encrypted, and delivered separately.
        if (offer != null && offer.revision==failure.revision && token != null) runCatching {
            LicenseClient.createIntegrityReport(context,offer,token,failure.kind,failure.expected,failure.actual)?.let { (id,body) ->
                com.example.license.IntegrityReportQueue.enqueue(context,id,body)
            }
        }.onFailure { AppLogStore.error("integrity","Relatório de divergência não pôde ser guardado") }
    }

    private fun saveSignalCapability(captured: Lease, offer: CloudOffer) {
        if (offer.grant == null) return
        synchronized(lock) {
            if (lease === captured && valid(captured)) {
                val rotated = signalOffer?.grant != offer.grant
                signalOffer = offer
                if (rotated) liveWake.trySend(Unit)
            }
        }
    }

    /** Reuse the authenticated cloud grant to confirm the head, without a fresh
     * device attestation when it is still valid. Keep the existing local
     * integrity check and fall back to the full manifest renewal on expiry. */
    private fun confirmDownloaded(context: Context, captured: Lease, offer: CloudOffer): CloudOffer {
        transition(context, captured) { Unit }
        if (!com.example.security.IntegrityGuard.isTrusted(context)) {
            LicenseClient.invalidateIntegritySession(context)
            throw CloudStaleSession()
        }
        if(captured.deadline.session != null) {
            negotiatedNetwork.lock()
            try {
                if(!valid(captured))throw CloudStaleSession()
                return CloudTransport.signal(offer)
            } finally { negotiatedNetwork.unlock();liveWake.trySend(Unit) }
        }
        return CloudSignalPolicy.confirmHead(offer, { CloudTransport.signal(it) }) { renew(context, captured) }
    }

    private fun verifyRetainedUiAfterCandidateFailure(context: Context, captured: Lease, store: CloudStore): Boolean {
        val selected = pinned ?: return false
        if (!stage8Ready || !valid(captured)) return false
        return try {
            val prior = store.authorizedManifest(selected.revisionId) ?: throw CloudIntegrityError()
            PostKeySecurity.verify(context,prior,store,{ valid(captured) },allModules = true)
            presentationRevision?.takeIf { it != selected.revisionId }?.let { id ->
                val visual = store.authorizedManifest(id) ?: throw CloudIntegrityError()
                if (readPresentation(visual,store) != CloudLivePresentation.labels.value) throw CloudIntegrityError()
            }
            valid(captured)
        } catch (_: CloudHttpError) {
            // A technical verifier outage is not proof of corruption. The previous
            // already verified execution may continue; no candidate is published.
            valid(captured)
        } catch (_: Exception) { false }
    }

    private fun prepareSecurity(context: Context, captured: Lease, offer: CloudOffer,
                                manifest: CloudManifest, store: CloudStore, allowHeld: Boolean = false) {
        if (!manifest.hasSecurityStage() || manifest.downloadProofVersion != DOWNLOAD_PROOF_VERSION ||
            !manifest.hasLivePresentation() || !manifest.hasEncryptedModules()) throw CloudManifestRejected()
        if (offer.malformedCacheKey) throw CloudIntegrityError()
        val cacheKey = offer.cacheKey ?: throw CloudAwaitingOffer()
        val negotiated = captured.deadline.session != null
        if (negotiated && offer.sessionProtocol != com.example.license.SessionLeaseContract.VERSION) throw CloudIntegrityError()
        if (negotiated && stage8Ready && captured.deadline.session?.phase == com.example.license.SessionLeaseContract.Phase.DEFINITIVE &&
            offer.matchesSession(requireNotNull(captured.deadline.session)) && confirmedSession.value === captured.deadline) return
        transition(context,captured) {
            if (negotiated) {
                // Only a signed, confirmed generation may be exposed. Keep no
                // prior product authorization while a different grant is provisional.
                GameSpaceSession.clear(captured.deadline)
                confirmedSession.value = null
                stage8Ready = false
            }
            val retained = store.authorize(cacheKey, { valid(captured) }, retainProduct = !negotiated && pinned != null && stage8Ready)
            if (!retained && pinned != null) {
                stage8Ready = false
                clearPresentation()
            }
        }
        // Existing compatible UI stays pinned during ordinary legitimate updates.
        // Initial assembly cannot expose any feature until the verifier succeeds.
        if (pinned == null || !stage8Ready) {
            // A cold process may already have a complete authorized cache.
            // Keep the neutral opening while still doing every Stage8 check;
            // neither a cached pointer nor this visual hint can open Home.
            val readyCache = store.hasReadyStartupRevision(manifest.revision, allowHeld)
            publishState(captured, CloudUpdateState.securityPreparation(readyCache))
        }
        val preservePinned = pinned?.revisionId?.let { it != manifest.revision } == true && stage8Ready
        val preparationStarted = SystemClock.elapsedRealtime()
        AppLogStore.diagnostic("startup", "CloudUpdateCoordinator.prepareSecurity", "Preparação de integridade iniciada")
        try {
            val walletRevision=com.example.license.CreditsClient.cacheUpdates.value
            var confirmedAccount: JSONObject?=null
            PostKeySecurity.prepare(context,offer,manifest,store,confirmSession = { confirmation ->
                if (negotiated) transition(context,captured) {
                    val saved = LicenseStorage.snapshot(context) ?: throw CloudStaleSession()
                    val provisional = offer.sessionToken ?: saved.grant ?: throw CloudIntegrityError()
                    val final = confirmation.signedToken ?: throw CloudIntegrityError()
                    val deadline = LicenseClient.confirmedNegotiatedSession(context,captured.key,offer,captured.deadline,provisional,final)
                        ?: throw CloudIntegrityError()
                    if (!LicenseStorage.promoteGrantIfCurrent(context,saved,final) { valid(captured) }) throw CloudStaleSession()
                    captured.deadline = deadline
                    confirmedAccount=confirmation.account
                }
            }) { valid(captured) }
            AppLogStore.diagnostic("startup", "CloudUpdateCoordinator.prepareSecurity",
                "Preparação inicial concluída", SystemClock.elapsedRealtime() - preparationStarted)
            // A new grant/candidate cannot reauthorize a process whose already
            // mapped active revision previously failed integrity.
            if (!stage8Ready) pinned?.let { active ->
                val activeManifest = store.authorizedManifest(active.revisionId) ?: throw CloudIntegrityError()
                PostKeySecurity.verify(context,activeManifest,store,{ valid(captured) },allModules = true)
            }
            transition(context,captured) {
                stage8Ready = true
                if (negotiated) {
                    // Keep data out of the provisional presentation and publish
                    // only after the exact locally verified signed promotion.
                    com.example.license.CreditsClient.receiveAccount(context,captured.key,confirmedAccount,walletRevision)
                    confirmedSession.value = captured.deadline
                }
                liveWake.trySend(Unit)
            }
            AppLogStore.diagnostic("startup", "CloudUpdateCoordinator.prepareSecurity",
                "Verificação final concluída", SystemClock.elapsedRealtime() - preparationStarted)
        } catch (failure: Exception) {
            if (failure !is java.util.concurrent.CancellationException)
                AppLogStore.warn("cloud", "stage=CloudUpdateCoordinator.prepareSecurity; Verificação interrompida; elapsed=${SystemClock.elapsedRealtime() - preparationStarted}ms", failure)
            // Definitive denial is handled immediately by the outer captured-
            // lease handler; don't spend time rechecking the old pinned UI.
            if (failure is VerifiedArtifactMismatch || (failure is CloudHttpError && CloudSignalPolicy.definitiveSessionDenied(failure.status,failure.code)))
                throw failure
            // A network interruption during /confirm does not invalidate the
            // previous verified bytes. Keep only their bounded, live interval.
            if ((failure is java.net.SocketException || failure is java.net.SocketTimeoutException ||
                    failure is java.net.UnknownHostException) && retainedUntil != null &&
                stage8Ready && valid(captured)) throw failure
            if (valid(captured) && (!preservePinned || !verifyRetainedUiAfterCandidateFailure(context,captured,store)))
                transition(context,captured) { stage8Ready = false; clearPresentation(); liveSocket.stop() }
            throw failure
        }
    }

    private fun runUpdate(context: Context, captured: Lease, initial: CloudOffer?, retry: Boolean, manual: Boolean,
                          recoverCurrent: Boolean = true) {
        if (pinned == null) CloudProgressNotification(context).clear()
        val local = local(context)
        if (pinned == null) {
            val cached = cachedStartupHint(initial?.revision ?: signalOffer?.revision, manual)
            if (cached) publishState(captured, CloudUpdateState(busy = true, cachedValidation = true))
            else {
                val retained = local.store.retainedTransferProgress()
                if (retained != null) publishState(captured, transferState(retained, true))
            }
        }
        var offer = initial ?: CloudOffer("unavailable",null,null,null)
        if (retry && (manual || initial == null)) offer = if (captured.deadline.session != null)
            signalOffer ?: throw CloudHttpError(409,"SESSION_REVALIDATION_REQUIRED") else renew(context, captured)
        saveSignalCapability(captured, offer)
        if (!valid(captured)) throw CloudStaleSession()
        var manifest: CloudManifest? = null
        var rejectedManifest = false
        if (offer.status == "available" || (offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION && offer.manifest != null)) {
            try {
                manifest = CloudManifest.verify(requireNotNull(offer.manifest), local.base)
                require(manifest.revision == offer.revision)
            } catch (_: Exception) {
                AppLogStore.warn("cloud", "Manifesto da atualização recusado")
                rejectedManifest = true
                manifest = null
                offer = CloudOffer("unavailable",null,null,null)
            }
        }
        if (rejectedManifest) throw CloudManifestRejected()
        val acknowledged = offer.acknowledgedRevision()
        val securityManifest = manifest ?: acknowledged?.let(local.store::authorizedManifest)
        if (securityManifest == null) {
            if (offer.status == "current" && recoverCurrent) {
                runUpdate(context,captured,renew(context,captured),false,manual,recoverCurrent = false)
                return
            }
            throw CloudAwaitingOffer()
        }
        if (manifest != null && !local.store.verifyOffer(manifest)) throw CloudManifestRejected()
        // A signed current manifest can repair missing cache without requesting
        // another attestation or rotating its already authenticated grant.
        if (offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION && manifest != null &&
            offer.status == "current") offer = offer.copy(status="available")
        prepareSecurity(context,captured,offer,securityManifest,local.store,allowHeld = manual)
        var preparedGrant = offer.grant
        var preparedRevision = securityManifest.revision
        var selectedThisRun = false
        // On process startup select the still-compatible complete local active
        // revision or the latest already-staged one. Never repin a running UI.
        if (pinned == null) {
            val selected = transition(context, captured) {
                local.store.select(manifest?.revision ?: offer.acknowledgedRevision(), allowHeld = manual)
            }
            if (selected != null) {
                val selectedManifest = local.store.authorizedManifest(selected.revisionId) ?: throw CloudIntegrityError()
                PostKeySecurity.verify(context,selectedManifest,local.store,{ valid(captured) },allModules = true)
                // This is the selected revision's own authenticated presentation,
                // not a newer live candidate. Read it before making Home visible.
                val selectedLabels = readPresentation(selectedManifest,local.store)
                transition(context,captured) {
                    if (pinned == null) {
                        pinned = selected
                        selectedThisRun = true
                        presentationRevision = selectedManifest.revision
                        CloudLivePresentation.publish(selectedLabels)
                    }
                }
            }
            publishState(captured, if (pinned != null) CloudUpdateState(active = pinned)
                else local.store.retainedTransferProgress()?.let { transferState(it, true) }
                    ?: CloudUpdateState())
        }
        if (offer.status == "current") {
            val acknowledged = offer.acknowledgedRevision()
            // The Worker may have acknowledged a staged revision whose local
            // manifest or bytes were damaged after we advertised it. Do not
            // report it ready or block recovery on a missing manifest; ask once
            // with the actual now-verified catalogue. A healthy pending revision
            // in a live process still waits for the next process as before.
            val availableLocally = acknowledged != null && (pinned?.revisionId == acknowledged ||
                (pinned != null && local.store.hasStagedRevision(acknowledged)))
            if (!availableLocally && recoverCurrent) {
                val refreshed = renew(context, captured)
                runUpdate(context, captured, refreshed, false, manual, recoverCurrent = false)
                return
            }
            if (!availableLocally) throw CloudAwaitingOffer()
            publishCachedPresentation(context,captured,offer,securityManifest,local.store)
            publishState(captured, CloudUpdateState(active = pinned))
            return
        }
        if (rejectedManifest) throw CloudManifestRejected()
        if (manifest == null) throw CloudAwaitingOffer()
        if (!local.store.verifyOffer(manifest)) throw CloudManifestRejected()
        if (pinned?.revisionId == manifest.revision) {
            if (selectedThisRun && offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION) {
                publishState(captured, CloudUpdateState(active=pinned))
                return
            }
            publishCachedPresentation(context,captured,offer,manifest,local.store)
            publishState(captured, CloudUpdateState(active = pinned))
            return
        }
        if (pinned == null && local.store.isHeld(manifest.revision) && !manual) {
            // A known inconclusive runtime trial needs a deliberate retry.
            // Repeated process kills during transfer, before any runtime opens,
            // never reach this branch.
            publishState(captured, transferState(local.store.transferProgress(manifest), false,
                "A preparação está pausada. Continue quando estiver pronto."))
            return
        }
        if (pinned != null && local.store.isStaged(manifest)) {
            publishCachedPresentation(context,captured,offer,manifest,local.store)
            publishState(captured, CloudUpdateState(active = pinned))
            return
        }
        var renewalCount = 0
        val notification = CloudProgressNotification(context)
        try { while (true) {
            if (!valid(captured)) throw CloudStaleSession()
            val current = requireNotNull(manifest)
            if (preparedRevision != current.revision || preparedGrant != offer.grant) {
                prepareSecurity(context,captured,offer,current,local.store,allowHeld = manual)
                preparedRevision = current.revision
                preparedGrant = offer.grant
            }
            transition(context, captured) { local.store.beginTransfer(current) }
            val unique = current.transferObjects().distinctBy { it.hash }
            val progress = local.store.transferProgress(current)
            val totalBytes = progress.totalBytes
            fun publishProgress() {
                if (!valid(captured)) throw CloudStaleSession()
                publishState(captured, transferState(progress, true))
                notification.update(progress.completed, progress.total, progress.bytes, totalBytes)
            }
            publishProgress()
            try {
                for (module in unique) {
                    if (!valid(captured)) throw CloudStaleSession()
                    if (local.store.valid(module)) {
                        if (module.kind == CLOUD_PRESENTATION_KIND) readPresentation(current,local.store)
                        if (!progress.hasVerified(module.hash)) {
                            progress.complete(module.hash)
                            publishProgress()
                        }
                        continue
                    }
                    if (progress.hasVerified(module.hash)) {
                        progress.recheckIncomplete(module.hash, local.store.partialLength(module))
                        publishProgress()
                    }
                    CloudTransport.fetch(offer, current, module, local.store, { valid(captured) }, { received ->
                        progress.update(module.hash, received)
                        publishProgress()
                    })
                    if (module.kind == CLOUD_PRESENTATION_KIND) readPresentation(current,local.store)
                    progress.complete(module.hash)
                    publishProgress()
                }
                // Integrity of the entire candidate is checked against the
                // authenticated catalog and module hashes before pointer changes.
                PostKeySecurity.verify(context,current,local.store,{ valid(captured) },allModules = true)
                // A token may expire during the transfer, or a release may have
                // been superseded. Confirm the authorized head before commit;
                // a still-valid token does not require another full attestation.
                if (!valid(captured)) throw CloudStaleSession()
                val latest = confirmDownloaded(context, captured, offer)
                saveSignalCapability(captured, latest)
                if (!valid(captured)) throw CloudStaleSession()
                if (latest.revision != current.revision) {
                    if (latest.status == "available" && renewalCount++ < 2) {
                        offer = latest
                        manifest = CloudManifest.verify(requireNotNull(latest.manifest), local.base)
                        require(manifest.revision == latest.revision && local.store.verifyOffer(manifest))
                        continue
                    }
                    throw CloudHttpError(409, "CLOUD_REVISION_CHANGED")
                }
                // `current` acknowledges the exact immutable revision of our
                // grant. An available replacement must carry the same signed
                // manifest byte for byte. We retain the already verified token.
                require(CloudSignalPolicy.confirms(latest, current)) { "Manifesto alterado durante a transferência." }
                if (latest.grant != preparedGrant) {
                    prepareSecurity(context,captured,latest,current,local.store,allowHeld = manual)
                    preparedGrant = latest.grant
                }
                if (!valid(captured)) throw CloudStaleSession()
                transition(context, captured) {
                    local.store.stage(current)
                    if (pinned == null) pinned = local.store.select(current.revision, allowHeld = manual)
                    runCatching { local.store.collectGarbage(pinned?.revisionId,presentationRevision) }
                        .onFailure { AppLogStore.warn("cloud", "Limpeza das revisões antigas falhou: ${it.javaClass.simpleName}") }
                }
                publishPresentation(context,captured,current,local.store)
                publishState(captured, CloudUpdateState(pinned, false, progress.total, progress.total,
                    totalBytes,totalBytes, if (pinned == null) "Os arquivos estão salvos. Continue quando estiver pronto." else ""))
                AppLogStore.milestone("cloud", "Atualização verificada e preparada")
                return
            } catch (failure: CloudHttpError) {
                if (failure.status == 403 && failure.code in setOf("KEY_DENIED","SESSION_DENIED")) {
                    if (lease === captured) LicenseClient.invalidateCloudSession(context, captured.key, captured.revision, captured.generation)
                    throw CloudStaleSession()
                }
                if ((CloudSignalPolicy.renew(failure.status, failure.code) || failure.status == 416) && renewalCount++ < 2 && valid(captured)) {
                    offer = renew(context, captured)
                    saveSignalCapability(captured, offer)
                    if (offer.status != "available") throw failure
                    manifest = CloudManifest.verify(requireNotNull(offer.manifest), local.base)
                    require(manifest.revision == offer.revision && local.store.verifyOffer(manifest))
                    continue
                }
                throw failure
            }
        } } finally { notification.clear() }
    }

    private fun readPresentation(manifest: CloudManifest, store: CloudStore): Map<String,Map<String,String>> {
        val descriptor = requireNotNull(manifest.uiPresentation)
        return try {
            CloudPresentationParser.parseFile(store.objectFile(descriptor.hash,CLOUD_PRESENTATION_KIND),descriptor)
        } catch (_: Exception) { throw CloudIntegrityError() }
    }

    private fun publishPresentation(context: Context, captured: Lease, manifest: CloudManifest, store: CloudStore) {
        val selected = pinned ?: return
        val actual = store.authorizedManifest(selected.revisionId) ?: throw CloudIntegrityError()
        if (!CloudPresentationPolicy.compatible(actual.modules.single { it.id == "ui-shell" }.hash,
                manifest.modules.single { it.id == "ui-shell" }.hash)) return
        val labels = readPresentation(manifest,store)
        transition(context,captured) {
            if (stage8Ready && pinned === selected) {
                presentationRevision = manifest.revision
                CloudLivePresentation.publish(labels)
            }
        }
    }

    /** A cached/staged label revision must still be the authenticated current
     * head and pass full integrity before any in-memory visual update. */
    private fun publishCachedPresentation(context: Context, captured: Lease, offer: CloudOffer,
                                          manifest: CloudManifest, store: CloudStore) {
        PostKeySecurity.verify(context,manifest,store,{ valid(captured) },allModules = true)
        val head = confirmDownloaded(context,captured,offer)
        saveSignalCapability(captured,head)
        if (!CloudSignalPolicy.confirms(head,manifest)) throw CloudHttpError(409,"CLOUD_REVISION_CHANGED")
        if (head.grant != offer.grant) prepareSecurity(context,captured,head,manifest,store)
        publishPresentation(context,captured,manifest,store)
    }

    /** Host may call on main: this is an in-memory pointer, no disk/network. */
    fun activeRevision(context: Context): CloudActiveRevision? {
        // Retry a torn read once on lease replacement, without blocking the UI
        // on the coordinator's disk lock or starting a network operation.
        repeat(2) {
            val current = lease ?: return null
            val active = pinned.takeIf { stage8Ready && !needsSession && valid(current) }
            if (current === lease) return active
        }
        return null
    }

    internal fun stagedFirst(id: String) = local?.store?.stagedFirst(id) == true

    internal fun firstInstallMarkerAvailable(marker: File, root: File, apk: String): Boolean {
        if (marker.exists()) return false
        val roots = root.listFiles() ?: return false
        return roots.none { it.name != apk && SHA256.matches(it.name) && File(it, "state.json").isFile }
    }

    internal fun canOfferFirstRestart(context: Context, id: String): Boolean = synchronized(lock) {
        val current = lease ?: return false
        val selection = local ?: return false
        if (activeRevision(context)?.revisionId != id || !GameSpaceSession.ownsCurrent(current.deadline, current.revision))
            return false
        selection.store.canOfferFirstRestart(id) && firstInstallMarkerAvailable(
            File(context.noBackupFilesDir, "cloud-install-complete-v1"), File(context.filesDir, "cloud"), selection.base.apk)
    }

    internal fun reserveFirstRestart(context: Context, id: String): Boolean = synchronized(lock) {
        val current = lease ?: return false
        if (activeRevision(context)?.revisionId != id || !GameSpaceSession.ownsCurrent(current.deadline, current.revision))
            return false
        checkStoredKey(context, current)
        local?.store?.reserveFirstRestart(id) claim@{
            val marker = File(context.noBackupFilesDir, "cloud-install-complete-v1")
            // Existing installs from before this marker can have another OB's
            // activation journal. Never restart them just for upgrading the APK.
            val apk = local?.base?.apk ?: return@claim false
            if (!firstInstallMarkerAvailable(marker, File(context.filesDir, "cloud"), apk)) return@claim false
            if (!LicenseStorage.flushBeforeRestart(context) || !marker.createNewFile()) return@claim false
            marker.outputStream().use { it.write(1); it.fd.sync() }
            true
        } == true
    }

    fun reportFailedForNextLaunch(context: Context, revisionId: String) {
        val app = context.applicationContext
        local(app).store.failed(revisionId)
        AppLogStore.warn("cloud", "Revisão não abriu; recuperação preparada para próxima abertura")
    }

    fun reportHealthy(context: Context, revisionId: String) {
        scope.launch {
            try {
                val store = local(context.applicationContext).store
                store.healthy(revisionId)
                // First actual Home draw after Stage8. Save a presentation-only
                // witness for this exact APK and KEY; never retain cache keys.
                synchronized(lock) {
                    val current = lease
                    val selection = local
                    if (current != null && selection != null && stage8Ready && !needsSession &&
                        pinned?.revisionId == revisionId && valid(current) &&
                        GameSpaceSession.ownsCurrent(current.deadline, current.revision)) {
                        LicenseStorage.recordFinalPresentation(context.applicationContext, current.key, selection.base.apk)
                    }
                }
                store.collectGarbage(pinned?.revisionId,presentationRevision)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Home already rendered. A failed disk write must not crash it,
                // nor report a healthy trial that was not committed.
                AppLogStore.warn("cloud", "Não foi possível registrar a confirmação ou limpar o cache da atualização")
            }
        }
    }

    /** Only safe before any module classes or views executed; host chooses
     * whether to retry same process. The failed revision is never silently reused. */
    fun reportLoadFailed(context: Context, revisionId: String, reason: String): Boolean {
        AppLogStore.warn("cloud", "Não foi possível abrir a revisão verificada")
        val app = context.applicationContext
        val local = local(app)
        synchronized(lock) {
            if (!stage8Ready || lease?.let(::valid) != true || needsSession || pinned?.revisionId != revisionId) return false
            local.store.failed(revisionId)
            pinned = local.store.active()
            clearPresentation()
            mutableState.value = mutableState.value.copy(active = pinned, busy = false,
                message = if (pinned == null) "Não foi possível abrir a atualização. Tente novamente." else "")
            return pinned != null
        }
    }
}


package com.example.license

import android.content.Context
import com.example.basepatch.StartupPresentation
import com.example.cloud.ui.ProvisionalHome
import com.example.cloud.ui.ProvisionalHomeNavigation
import com.example.cloud.ui.ProvisionalHomePresentation
import com.example.cloud.ui.ProvisionalHomeRoute
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.layout
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class GatePhase { Activating, Offline, Form }

/** These two models contain no Activity, View or navigation references. A
 * normal Activity finish does not end the Android process or its previously
 * verified session. Process death creates fresh models and requires online
 * validation; a disk grant is never used as authority here. */
internal class ProcessLicenseModels : androidx.lifecycle.ViewModelStoreOwner {
    override val viewModelStore = androidx.lifecycle.ViewModelStore()
    companion object { val current = ProcessLicenseModels() }
}

/** Process-owned session metadata, distinct from transient activation UI. */
internal class LicenseGateState : ViewModel() {
    var checkedEntry by mutableStateOf(-1L)
    var authorized by mutableStateOf(false)
    var grantDeadline by mutableStateOf<LicenseClient.GrantDeadline?>(null, androidx.compose.runtime.referentialEqualityPolicy())
    var remoteConfirmed by mutableStateOf(false)
    var grantRevision by mutableStateOf(GameSpaceSession.revision())
    var sessionRetryMessage by mutableStateOf("")
    var offline by mutableStateOf(false)
    var policyEntry by mutableStateOf(-1L)
    val revalidation = Mutex()
    var published by mutableStateOf<LicenseClient.GrantDeadline?>(null, androidx.compose.runtime.referentialEqualityPolicy())
    var grantKeyFingerprint: String? = null
    var publishedKeyFingerprint: String? = null
    var retryTemporary by mutableStateOf(false)
    var awaitingPolicyForGrant by mutableStateOf(false)
    var restoring by mutableStateOf(false)
    var commercialAccess by mutableStateOf(CommercialAccess.UNAVAILABLE)
    var commercialPlanEndsAt: Long? = null
    var purchaseReturnPending = false
    // Presentation-only witness of an actual prior Home draw for this KEY.
    var priorHome by mutableStateOf(false)
    // The earlier feature grant, if any, is retained solely for an already
    // launched game until the original signed deadline or foreground return.
    private var continuedGameGrant: LicenseClient.GrantDeadline? = null

    private var signingEntry = -1L
    private var signingCheck: Deferred<LicenseClient.SigningPreflight?>? = null

    fun prepareSigningCheck(context: Context, entry: Long) {
        if (signingEntry == entry) return
        signingCheck?.cancel()
        signingEntry = entry
        signingCheck = viewModelScope.async(Dispatchers.IO) {
            try {
                if (LicenseStorage.hasFinalPresentationMarker(context) && isOnline(context) &&
                    ProcessForegroundEntries.isForeground())
                    LicenseClient.prepareSigningPreflight()
                else null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // An optional prefetch may fail; the normal verification still runs.
                null
            }
        }
    }

    suspend fun takeSigningCheck(entry: Long): LicenseClient.SigningPreflight? {
        if (entry != signingEntry) return null
        val check = signingCheck ?: return null
        signingCheck = null // one use, never reused for another activation
        return try {
            check.await()?.takeIf { it.fresh() && signingEntry == entry }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            if (!currentCoroutineContext().isActive) throw cancelled
            null
        }
    }


    suspend fun acceptFresh(result: LicenseClient.ActivationResult, deadline: LicenseClient.GrantDeadline,
                            revision: Long, policyReady: () -> Boolean,
                            allowGameContinuation: () -> Boolean = { false },
                            suspendCloud: suspend () -> Boolean = { false },
                            acceptCloud: suspend () -> Boolean): Boolean {
        val active = result.commercialAccess == CommercialAccess.ACTIVE
        fun current() = result.success && result.grant === deadline && deadline.remainingMs() > 0L &&
            GameSpaceSession.revision() == revision && (!active || policyReady()) && result.cloudKeyFingerprint != null
        if (!current()) return false
        if (!(if (active) acceptCloud() else suspendCloud()) || !current()) return false
        // A signed KEY can be valid without granting any protected functionality.
        // In particular, no blocked result is ever passed to the cloud authorizer.
        if (active && deadline.provisional) {
            clearPublished()
        } else if (active) {
            if (!GameSpaceSession.publish(deadline, revision)) return false
            continuedGameGrant = null
            published = deadline
            publishedKeyFingerprint = result.cloudKeyFingerprint
        } else {
            val keepOld = result.commercialAccess in setOf(CommercialAccess.TRIAL_EXHAUSTED, CommercialAccess.UNAVAILABLE) &&
                allowGameContinuation() &&
                GameSpaceSession.retainOpenedGame(published ?: continuedGameGrant, revision)
            if (keepOld) {
                continuedGameGrant = published ?: continuedGameGrant
                published = null
                publishedKeyFingerprint = null
            } else clearPublished()
        }
        commercialAccess = result.commercialAccess
        commercialPlanEndsAt = result.commercialPlanEndsAt
        grantRevision = revision
        grantKeyFingerprint = result.cloudKeyFingerprint
        grantDeadline = deadline
        authorized = true
        remoteConfirmed = !deadline.provisional
        offline = false
        retryTemporary = false
        awaitingPolicyForGrant = false
        sessionRetryMessage = if (commercialAccess == CommercialAccess.UNAVAILABLE)
            "Não foi possível confirmar seu acesso agora. Tente novamente." else ""
        return true
    }

    fun clearPublished() {
        published?.let { if (GameSpaceSession.clear(it)) CreditsClient.clearConfirmation() }
        continuedGameGrant?.let { if (GameSpaceSession.clear(it)) CreditsClient.clearConfirmation() }
        published = null
        publishedKeyFingerprint = null
        continuedGameGrant = null
    }

    override fun onCleared() = clearPublished()
}

private fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** Etapas concluídas da verificação (índice da etapa em andamento) a partir dos marcos reais de activate(). */
private fun verifyStepFor(progress: Int): Int = when {
    progress < 8 -> 0   // conferindo a assinatura do servidor
    progress < 45 -> 1  // identidade do dispositivo (chave, desafio, prova)
    progress < 54 -> 2  // atestação e integridade do aplicativo
    progress < 72 -> 3  // validação da licença no servidor
    progress < 91 -> 4  // autorização assinada
    else -> 5           // gravação da autorização
}

@Composable
internal fun LicenseGate(content: @Composable (
    remoteConfirmed: Boolean,
    initialRoute: ProvisionalHomeRoute?,
    waitingPresentation: (@Composable () -> Unit)?,
    onInitialRouteApplied: () -> Unit,
    onActiveRouteChanged: (ProvisionalHomeRoute) -> Unit
) -> Unit) {
    val context = LocalContext.current
    val opening = remember { movableContentOf { NeutralOpening() } }
    // The public Home can move into the verified host's waiting slot, preserving
    // its scroll and composition until the authorized UI can actually replace it.
    val publicHome = remember {
        movableContentOf<ProvisionalHomePresentation> { state ->
            ProvisionalHome(state.route, state.navigate, state.failure, state.busy,
                definitive = state.definitive, paused = state.paused, onRetry = state.retry)
        }
    }
    var policyAttempt by remember { mutableStateOf(0) }
    val updates: UpdateState = androidx.lifecycle.viewmodel.compose.viewModel(viewModelStoreOwner = ProcessLicenseModels.current)
    var policyChecked by updates::checked
    val policyFailed = updates.failed
    val gate: LicenseGateState = androidx.lifecycle.viewmodel.compose.viewModel(viewModelStoreOwner = ProcessLicenseModels.current)
    val foregroundEntry by ProcessForegroundEntries.entry.collectAsState()
    val processForeground by ProcessForegroundEntries.foreground.collectAsState()
    val invalidation by GameSpaceSession.invalidation.collectAsState()
    val deferredCommercialCheck by GameSpaceSession.commercialCheckOnReturn.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val cloudState by com.example.cloud.CloudUpdateCoordinator.state.collectAsState()
    val definitiveSession by com.example.cloud.CloudUpdateCoordinator.definitiveSession.collectAsState()
    DisposableEffect(Unit) {
        ProcessForegroundEntries.register()
        onDispose {}
    }
    DisposableEffect(lifecycleOwner, gate) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && gate.purchaseReturnPending) {
                gate.purchaseReturnPending = false
                // A very quick external return may be coalesced by ProcessLifecycleOwner.
                // Only force a check for that same entry, not the normal new entry.
                if (!gate.restoring && gate.checkedEntry == ProcessForegroundEntries.entry.value)
                    gate.checkedEntry = -1L
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(foregroundEntry, processForeground) {
        if (!ProcessForegroundEntries.isForeground()) return@LaunchedEffect
        // One update-policy request for a real foreground entry; Activity
        // resumes or permission/navigation transitions are not new entries.
        if (gate.policyEntry != foregroundEntry) {
            val current = gate.grantDeadline
            // A live negotiated lease already has a signed deadline. Resume the
            // authenticated live connection; only expiry needs the full entry flow.
            if (current?.session != null && !current.provisional && current.remainingMs() > 0 &&
                gate.authorized && gate.remoteConfirmed && updates.checked && updates.lastAllowed &&
                !updates.failed && !updates.unavailable && updates.required == null && !deferredCommercialCheck &&
                GameSpaceSession.ownsCurrent(current,gate.grantRevision) &&
                com.example.cloud.CloudUpdateCoordinator.ownsDefinitive(current,gate.grantRevision)) {
                gate.policyEntry = foregroundEntry
                gate.checkedEntry = foregroundEntry
                return@LaunchedEffect
            }
            gate.prepareSigningCheck(context.applicationContext, foregroundEntry)
            if (foregroundEntry > 0L && updates.checked) updates.refresh(context.applicationContext, resumed = !updates.failed, foregroundOnly = true)
            gate.policyEntry = foregroundEntry
        }
    }
    LaunchedEffect(policyAttempt, processForeground) {
        if (!ProcessForegroundEntries.isForeground()) return@LaunchedEffect
        if (policyChecked && !updates.failed) return@LaunchedEffect
        if (policyAttempt == 0 && policyChecked) return@LaunchedEffect
        updates.refresh(context, resumed = false, foregroundOnly = true)
    }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var authorized by gate::authorized
    var grantDeadline by gate::grantDeadline
    var remoteConfirmed by gate::remoteConfirmed
    var checkedEntry by gate::checkedEntry
    var grantRevision by gate::grantRevision
    var provisionalRoute by rememberSaveable(grantRevision) { mutableStateOf(ProvisionalHomeRoute.HOME) }
    var provisionalRoutePending by rememberSaveable(grantRevision) { mutableStateOf(false) }
    var sessionRetryMessage by gate::sessionRetryMessage
    val revalidation = gate.revalidation
    var activating by remember { mutableStateOf(false) }
    var offline by gate::offline
    var retrying by remember { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf(false) }
    var restoring by gate::restoring
    var verifyStep by remember { mutableStateOf(0) }
    var retryRequests by remember { mutableStateOf(0) }
    var licenseKey by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    // Stay on the scrollable form after a failure, even while editing or rotating.
    var useScrollableForm by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var progressMessage by remember { mutableStateOf("Preparando ativação segura") }
    fun policyReadyNow() = gate.policyEntry == foregroundEntry && updates.checked && !updates.failed && !updates.checking && updates.required == null && !updates.unavailable
    fun retainedNow(): Boolean {
        val previous=gate.published
        return gate.commercialAccess == CommercialAccess.ACTIVE &&
            !deferredCommercialCheck &&
            SessionPolicy.allowRetainedInteraction(previous?.remainingMs() ?: 0L,
            GameSpaceSession.ownsCurrent(previous,grantRevision) && authorized && remoteConfirmed && gate.publishedKeyFingerprint != null,
            updates.lastAllowed, updates.required != null || updates.unavailable ||
            (updates.failed && !updates.temporaryFailure) || (sessionRetryMessage.isNotBlank() && !gate.retryTemporary))
    }
    fun canCheckKeyNow() = policyReadyNow() || (gate.policyEntry == foregroundEntry && !updates.checking &&
        updates.failed && updates.temporaryFailure && retainedNow())
    val policyReady = policyReadyNow()
    val sameSession = grantRevision == invalidation.revision && grantRevision == GameSpaceSession.revision()
    val published = gate.published
    val retained = retainedNow()

    // The coordinator only publishes this after the server's signed phase
    // confirmation and local Stage8 barrier. Never publish a provisional grant.
    LaunchedEffect(definitiveSession, authorized, grantRevision, grantDeadline, policyReady) {
        val pending = grantDeadline ?: return@LaunchedEffect
        if (!authorized || pending.session == null || grantRevision != GameSpaceSession.revision()) return@LaunchedEffect
        val confirmed = definitiveSession
        if (confirmed == null) {
            if (remoteConfirmed) { gate.clearPublished(); remoteConfirmed = false }
            return@LaunchedEffect
        }
        if (!policyReadyNow() || !com.example.cloud.CloudUpdateCoordinator.ownsDefinitive(confirmed,grantRevision)) return@LaunchedEffect
        if (!GameSpaceSession.ownsCurrent(confirmed,grantRevision) && !GameSpaceSession.publish(confirmed,grantRevision)) return@LaunchedEffect
        grantDeadline = confirmed
        gate.published = confirmed
        gate.publishedKeyFingerprint = gate.grantKeyFingerprint
        remoteConfirmed = true
    }

    val animatedProgress by animateIntAsState(
        targetValue = progress,
        animationSpec = tween(450, easing = LinearOutSlowInEasing),
        label = "activation-progress"
    )

    LaunchedEffect(deferredCommercialCheck, lifecycleState) {
        if (deferredCommercialCheck && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
            // If settlement arrived just after the user returned to Home in the
            // same entry, perform the same one-shot process return check now.
            GameSpaceSession.onProcessForeground()
        }
    }

    // A protected endpoint can revoke a session while a different screen is
    // composed. The process grant was already cleared synchronously by its
    // caller; reflect that verdict in the existing activation form as well.
    LaunchedEffect(invalidation.revision) {
        if (grantRevision != invalidation.revision) {
            authorized = false
            remoteConfirmed = false
            grantDeadline = null
            offline = false
            sessionRetryMessage = ""
            gate.retryTemporary = false
            gate.awaitingPolicyForGrant = false
            gate.commercialAccess = CommercialAccess.UNAVAILABLE
            gate.commercialPlanEndsAt = null
            gate.priorHome = false
            gate.clearPublished()
            if (invalidation.commercialCheck)
                com.example.cloud.CloudUpdateCoordinator.suspendForCommercialRecheck(invalidation.revision)
            val key = withContext(Dispatchers.IO) { LicenseStorage.readLicenseKey(context) }
            if (GameSpaceSession.revision() == invalidation.revision && grantRevision != invalidation.revision) {
                licenseKey = key.orEmpty()
                message = if (invalidation.commercialCheck) "" else invalidation.message
                grantRevision = invalidation.revision
                checkedEntry = if (invalidation.commercialCheck) -1L else foregroundEntry
            }
        }
    }

    if (!policyChecked && !authorized) {
        opening()
        return
    }
    if (policyFailed && !isOnline(context)) {
        LaunchedEffect(policyAttempt, processForeground) {
            if (!ProcessForegroundEntries.isForeground()) return@LaunchedEffect
            while (ProcessForegroundEntries.isForeground() && !isOnline(context)) delay(1500)
            if (ProcessForegroundEntries.isForeground()) {
                policyChecked = false
                policyAttempt++
            }
        }
        if (!authorized) {
            SessionBlockedNotice {
                OfflineNotice(retrying = false, onRetry = { policyChecked = false; policyAttempt++ })
            }
            return
        }
    }
    if (updates.required != null || updates.unavailable) {
        // The Worker has explicitly required an update. This is not a network
        // failure: unmount Home and revalidate if the policy later changes.
        LaunchedEffect(Unit) {
            authorized = false
            remoteConfirmed = false
            grantDeadline = null
            checkedEntry = -1L
            gate.commercialAccess = CommercialAccess.UNAVAILABLE
            gate.commercialPlanEndsAt = null
            gate.clearPublished()
        }
        UpdateNotice(updates) { policyChecked = false; policyAttempt++ }
        return
    }
    if (policyFailed && !authorized) {
        UpdateNotice(updates) { policyChecked = false; policyAttempt++ }
        return
    }

    suspend fun acceptFresh(result: LicenseClient.ActivationResult, deadline: LicenseClient.GrantDeadline, revision: Long): Boolean {
        val accepted=gate.acceptFresh(result,deadline,revision,::policyReadyNow,
            allowGameContinuation = { !ProcessForegroundEntries.isForeground() },
            suspendCloud = {
                com.example.cloud.CloudUpdateCoordinator.suspendAuthorization(context.applicationContext, result, revision)
            }) {
            if (result.sessionRenewal) com.example.cloud.CloudUpdateCoordinator.ownsDefinitive(deadline,revision)
            else com.example.cloud.CloudUpdateCoordinator.acceptAuthorization(context.applicationContext,result,revision)
        }
        if (accepted) com.example.data.logs.AppLogStore.milestone("license", "Sessão confirmada")
        return accepted
    }

    fun activate() {
        if (!ProcessForegroundEntries.isForeground() || activating || lookingUp || licenseKey.isBlank()) return
        keyboard?.hide()
        if (!isOnline(context)) {
            message = ""
            offline = true
            return
        }
        message = ""
        // A mesma KEY consultada é a que segue para a verificação completa, mesmo que o campo mude.
        val enteredKey = licenseKey.trim()
        val requestedEntry = foregroundEntry
        val requestedRevision = GameSpaceSession.revision()
        lookingUp = true
        scope.launch {
            try {
                revalidation.withLock {
                if (GameSpaceSession.revision() != requestedRevision || authorized || !policyReadyNow()) return@withLock
                // Consulta inicial: só informa se a KEY existe. Não autoriza nada; a verificação completa
                // (e a revalidação da KEY no Worker) continua obrigatória.
                val lookup = try {
                    withContext(Dispatchers.IO) { LicenseClient.keyExists(enteredKey) }
                } finally {
                    lookingUp = false
                }
                when (lookup.status) {
                    LicenseClient.KeyLookup.Status.Exists -> Unit
                    // Só uma KEY existente segue para a verificação completa; timeout, erro do servidor
                    // e resposta inesperada (Unavailable) param aqui com a própria mensagem.
                    LicenseClient.KeyLookup.Status.NotFound,
                    LicenseClient.KeyLookup.Status.Failed,
                    LicenseClient.KeyLookup.Status.Unavailable -> {
                        message = lookup.message.ifBlank { "Não foi possível consultar a chave agora. Tente novamente." }
                        return@launch
                    }
                    LicenseClient.KeyLookup.Status.Offline -> {
                        message = ""
                        offline = true
                        return@launch
                    }
                }
                if (!policyReadyNow() || GameSpaceSession.revision() != requestedRevision || authorized) return@withLock
                gate.priorHome = false
                provisionalRoute = ProvisionalHomeRoute.HOME
                provisionalRoutePending = false
                activating = true
                verifyStep = 0
                progress = 4
                progressMessage = "Preparando ativação segura"
                val result = withContext(Dispatchers.IO) {
                    LicenseClient.activate(context, enteredKey) { value, stage ->
                        progress = maxOf(progress, value.coerceIn(0, 100))
                        progressMessage = stage
                        verifyStep = maxOf(verifyStep, verifyStepFor(value))
                    }
                }
                if (result.success) {
                    progress = maxOf(progress, 92)
                    progressMessage = "Verificando a integridade da instalação"
                    verifyStep = maxOf(verifyStep, 6)
                    val update = withContext(Dispatchers.IO) {
                        AppUpdateClient.checkLocalAccess(context)
                    }
                    val deadline = result.grant.takeIf { update.allowed }
                    if (deadline != null && GameSpaceSession.revision() == requestedRevision &&
                        (result.commercialAccess != CommercialAccess.ACTIVE ||
                            (updates.checked && !updates.checking && !updates.failed && updates.required == null && !updates.unavailable))) {
                        // The protected stage runs after this accepted KEY. Do not
                        // report stage eight complete before the cloud verifier.
                        val accepted=acceptFresh(result,deadline,requestedRevision)
                        if (!accepted) {
                            gate.awaitingPolicyForGrant = !policyReadyNow()
                            sessionRetryMessage = "A sessão precisa ser confirmada novamente."
                        }
                        message = if (accepted) "" else "A autorização precisa ser confirmada novamente."
                    } else {
                        if (!update.allowed) LicenseClient.invalidateIntegritySession(context)
                        message = update.message.ifBlank { "A autorização expirou. Faça a validação novamente." }
                    }
                } else if (result.offline) {
                    message = ""
                    offline = true
                } else {
                    message = result.message
                }
                }
            } finally {
                lookingUp = false
                activating = false
                if (requestedEntry == foregroundEntry) checkedEntry = requestedEntry
            }
        }
    }

    // Temporary communication errors cannot extend or revoke the existing
    // signed interval. Only the actually published process grant is retained.
    fun discardExpiredGrant() {
        if ((grantDeadline?.remainingMs() ?: 0L) <= 0L) {
            authorized = false
            remoteConfirmed = false
            grantDeadline = null
        }
    }

    suspend fun validateSaved(entry: Long = foregroundEntry) = revalidation.withLock {
        if (!ProcessForegroundEntries.isForeground() || entry != foregroundEntry || activating || lookingUp || updates.required != null || updates.unavailable ||
            !canCheckKeyNow() ||
            (checkedEntry == entry && !offline && sessionRetryMessage.isBlank() && !gate.awaitingPolicyForGrant)) return@withLock
        restoring = true
        val restoreStarted = android.os.SystemClock.elapsedRealtime()
        com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.restore", "Restauração iniciada")
        if (policyReadyNow()) gate.awaitingPolicyForGrant = false
        sessionRetryMessage = ""
        gate.retryTemporary = false
        try {
            val readStarted = android.os.SystemClock.elapsedRealtime()
            val (savedKey, priorHome) = withContext(Dispatchers.IO) {
                val saved = LicenseStorage.readLicenseKey(context)
                saved to (saved != null && LicenseStorage.hasFinalPresentationMarker(context))
            }
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.localRead", "Leitura local concluída",
                android.os.SystemClock.elapsedRealtime() - readStarted)
            if (savedKey == null || (gate.publishedKeyFingerprint != null &&
                com.example.cloud.CloudUpdateCoordinator.keyFingerprint(savedKey) != gate.publishedKeyFingerprint)) {
                if (gate.published != null) withContext(Dispatchers.IO) {
                    LicenseStorage.invalidateSession(context.applicationContext,"A licença salva precisa ser confirmada novamente.")
                    CreditsClient.clearConfirmation()
                }
                authorized = false
                remoteConfirmed = false
                grantDeadline = null
                offline = false
                gate.clearPublished()
                return@withLock
            }
            if (!isOnline(context)) {
                discardExpiredGrant()
                offline = true
                gate.retryTemporary = true
                return@withLock
            }
            offline = false
            val request = currentCoroutineContext()
            val requestedRevision = GameSpaceSession.revision()
            val started = android.os.SystemClock.elapsedRealtime()
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.verifyRequest", "Consulta de validação iniciada")
            val signingPreflight = gate.takeSigningCheck(entry)
            if (!ProcessForegroundEntries.isForeground() || entry != foregroundEntry) return@withLock
            val restoreResult = SessionPolicy.revalidate {
                if (!ProcessForegroundEntries.isForeground()) throw kotlinx.coroutines.CancellationException("Process entered background")
                LicenseClient.revalidateStored(context, stillCurrent = { request.isActive && ProcessForegroundEntries.isForeground() },
                    signingPreflight = signingPreflight)
            }
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.verifyRequest",
                if (restoreResult.success) "Consulta e verificação concluídas" else "Consulta encerrada sem confirmação",
                android.os.SystemClock.elapsedRealtime() - started)
            if (entry != foregroundEntry) return@withLock
            if (restoreResult.success) {
                val localStarted = android.os.SystemClock.elapsedRealtime()
                val update = withContext(Dispatchers.IO) { AppUpdateClient.checkLocalAccess(context) }
                com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.localAccess",
                    if (update.allowed) "Conferência local concluída" else "Conferência local não autorizada",
                    android.os.SystemClock.elapsedRealtime() - localStarted)
                if (entry != foregroundEntry) return@withLock
                val deadline = restoreResult.grant.takeIf {
                    update.allowed && GameSpaceSession.revision() == requestedRevision
                }
                if (!update.allowed) LicenseClient.invalidateIntegritySession(context)
                if (deadline != null && restoreResult.commercialAccess == CommercialAccess.ACTIVE &&
                    (!updates.checked || updates.checking || updates.failed || updates.required != null || updates.unavailable)) {
                    // The KEY response is real, but the update policy has not
                    // accepted this new interval. Keep only the old published
                    // deadline; retry after the policy becomes available.
                    gate.awaitingPolicyForGrant = true
                    return@withLock
                }
                val publishStarted = android.os.SystemClock.elapsedRealtime()
                val accepted=deadline != null && acceptFresh(restoreResult,deadline,requestedRevision)
                if (accepted) gate.priorHome = priorHome
                com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.publishUi",
                    if (accepted) "Sessão entregue à interface" else "Interface ainda aguardando confirmação",
                    android.os.SystemClock.elapsedRealtime() - publishStarted)
                if (!accepted) {
                    if (deadline != null && !policyReadyNow() && retainedNow()) {
                        gate.awaitingPolicyForGrant = true
                        return@withLock
                    }
                    gate.awaitingPolicyForGrant = !policyReadyNow() && deadline != null
                    authorized = false
                    remoteConfirmed = false
                    grantDeadline = null
                    offline = false
                    gate.clearPublished()
                    if (deadline != null) sessionRetryMessage = "A sessão precisa ser confirmada novamente."
                }
                message = if (accepted) "" else update.message.ifBlank { "A autorização expirou. Faça a validação novamente." }
            } else if (restoreResult.offline || restoreResult.temporary) {
                discardExpiredGrant()
                gate.retryTemporary = true
                if (!policyReadyNow()) gate.awaitingPolicyForGrant = true
                offline = restoreResult.offline
                message = ""
                if (!offline) sessionRetryMessage = restoreResult.message.ifBlank {
                    "Não foi possível confirmar a sessão agora. Tente novamente."
                }
                com.example.data.logs.AppLogStore.warn("license", "Validação da sessão temporariamente indisponível")
            } else {
                // Definitive refusals are already CAS-revoked by LicenseClient.
                // Other non-transient failure never leaves a live UI grant.
                authorized = false
                remoteConfirmed = false
                grantDeadline = null
                gate.clearPublished()
                gate.awaitingPolicyForGrant = false
                offline = false
                licenseKey = savedKey
                message = restoreResult.message.ifBlank { "Não foi possível confirmar esta sessão. Tente novamente." }
                com.example.data.logs.AppLogStore.warn("license", if (restoreResult.rejected)
                    "Sessão recusada pelo servidor" else "Sessão não pôde ser confirmada")
            }
        } finally {
            restoring = false
            if (currentCoroutineContext().isActive && ProcessForegroundEntries.isForeground() && entry == foregroundEntry) checkedEntry = entry
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.restore", "Restauração encerrada",
                android.os.SystemClock.elapsedRealtime() - restoreStarted)
        }
    }

    LaunchedEffect(foregroundEntry, activating, lookingUp, processForeground) {
        if (!ProcessForegroundEntries.isForeground()) return@LaunchedEffect
        // Observe policy readiness without cancelling a KEY request just because
        // the parallel policy query finished or began while it was in flight.
        snapshotFlow {
            SessionPolicy.EntryCheck(foregroundEntry,checkedEntry,policyReadyNow(),
                canCheckKeyNow() && !activating && !lookingUp,gate.awaitingPolicyForGrant)
        }.collect { request -> if (request.due) validateSaved(request.entry) }
    }

    // Failed update-policy queries are retried without users having to press
    // a button while an original signed authorization is still live.
    LaunchedEffect(policyFailed, updates.temporaryFailure, authorized, processForeground) {
        while (ProcessForegroundEntries.isForeground() && authorized && updates.failed && updates.temporaryFailure) {
            delay(30_000L)
            if (ProcessForegroundEntries.isForeground() && !updates.checking && isOnline(context))
                updates.refresh(context.applicationContext, resumed = false, foregroundOnly = true)
        }
    }

    LaunchedEffect(processForeground) {
        if (!ProcessForegroundEntries.isForeground()) return@LaunchedEffect
        snapshotFlow { retryRequests }.collect { requests ->
            if (requests == 0 || (!offline && sessionRetryMessage.isBlank()) || retrying) return@collect
            retrying = true
            try {
                delay(500)
                if (!ProcessForegroundEntries.isForeground()) return@collect
                val hasSavedKey = withContext(Dispatchers.IO) { LicenseStorage.readLicenseKey(context) } != null
                if (!ProcessForegroundEntries.isForeground()) return@collect
                if (hasSavedKey) {
                    validateSaved()
                } else if (isOnline(context)) {
                    offline = false
                    if (licenseKey.isNotBlank()) activate()
                }
            } finally {
                retrying = false
            }
        }
    }

    LaunchedEffect(offline, processForeground) {
        var wait = 1500L
        while (offline && ProcessForegroundEntries.isForeground()) {
            delay(wait)
            if (offline && ProcessForegroundEntries.isForeground() && !retrying && isOnline(context)) {
                retryRequests++
                wait = 6000L
            } else {
                wait = 1500L
            }
        }
    }

    LaunchedEffect(authorized, processForeground, grantDeadline) {
        if (!authorized || !ProcessForegroundEntries.isForeground() || grantDeadline?.provisional == true) return@LaunchedEffect
        var immediate = false
        val request = currentCoroutineContext()
        while (ProcessForegroundEntries.isForeground()) {
            val scheduled = grantDeadline
            if (!immediate) {
                // Start renewal before the hard deadline, but do not loop at high frequency if
                // the KEY itself is ending soon and another signed grant cannot extend it.
                val left = grantDeadline?.remainingMs() ?: break
                delay(if (scheduled?.session != null) scheduled.renewalDelayMs()
                    else if (left > 60_000L) minOf(5 * 60_000L, left - 60_000L) else left.coerceAtLeast(1L))
                val remaining = grantDeadline?.remainingMs() ?: break
                if (remaining <= 0L) break
            }
            immediate = false
            val renewal: Pair<LicenseClient.ActivationResult, LicenseClient.GrantDeadline?>? = revalidation.withLock {
                // A foreground check has priority and may already have renewed this grant.
                if (!ProcessForegroundEntries.isForeground() || restoring || checkedEntry != foregroundEntry || !policyReadyNow() || scheduled !== grantDeadline) {
                    return@withLock null
                }
                val requestedRevision = GameSpaceSession.revision()
                val refreshed = SessionPolicy.revalidate {
                    val local = AppUpdateClient.checkLocalAccess(context)
                    if (!local.allowed) {
                        LicenseClient.invalidateIntegritySession(context)
                        LicenseClient.ActivationResult(false, local.message) to null
                    } else if (!ProcessForegroundEntries.isForeground()) {
                        throw kotlinx.coroutines.CancellationException("Process entered background")
                    } else {
                        val refresh = if (scheduled?.session != null)
                            com.example.cloud.CloudUpdateCoordinator.renewNegotiated(context,scheduled)
                        else LicenseClient.revalidateStored(context, stillCurrent = { request.isActive && ProcessForegroundEntries.isForeground() })
                        refresh to refresh.grant.takeIf { refresh.success }
                    }
                }
                // If the app came back to the foreground while this request was
                // already in flight, use its fresh result instead of immediately
                // sending the same validation a second time.
                val fresh = refreshed.second
                if (fresh != null) {
                    if (acceptFresh(refreshed.first,fresh,requestedRevision)) {
                        checkedEntry = foregroundEntry
                        message = ""
                        refreshed
                    } else if (!policyReadyNow() && retainedNow()) {
                        gate.awaitingPolicyForGrant = true
                        LicenseClient.ActivationResult(false,"A política de atualização precisa ser confirmada.",temporary=true) to null
                    } else {
                        LicenseClient.ActivationResult(false,"A sessão precisa ser confirmada novamente.") to null
                    }
                } else refreshed
            }
            val (result, deadline) = renewal ?: continue
            if ((result.offline || result.temporary) && (grantDeadline?.remainingMs() ?: 0L) > 0) {
                com.example.data.logs.AppLogStore.warn("license", "Renovação da sessão temporariamente indisponível")
                immediate = true
                delay(10_000L)
                continue
            }
            if (deadline == null || deadline.remainingMs() <= 0L) {
                remoteConfirmed = false
                authorized = false
                grantDeadline = null
                offline = result.offline
                message = if (result.offline) "" else result.message.ifBlank {
                    "A licença ou a integridade da instalação não pôde ser confirmada."
                }
                break
            }
            // Success was published inside the lock, before a waiting entry can run.
        }
    }

    // An unfinished background request never extends the signed access interval.
    val effectiveDeadline = if (!policyReady && published != null) published else grantDeadline
    LaunchedEffect(authorized, effectiveDeadline) {
        if (!authorized) return@LaunchedEffect
        while (true) {
            val remaining = effectiveDeadline?.remainingMs() ?: 0L
            if (remaining <= 0L) break
            delay(minOf(30_000L, remaining))
        }
        if (effectiveDeadline !== grantDeadline && effectiveDeadline !== gate.published) return@LaunchedEffect
        val commercialBoundary = gate.commercialAccess != CommercialAccess.ACTIVE ||
            (gate.commercialPlanEndsAt != null && effectiveDeadline?.wallMs == gate.commercialPlanEndsAt)
        remoteConfirmed = false
        authorized = false
        grantDeadline = null
        gate.clearPublished()
        offline = !isOnline(context)
        if (commercialBoundary) {
            checkedEntry = -1L
            sessionRetryMessage = if (offline) "" else "Confirme novamente seu acesso."
            message = ""
        } else if (!offline && sessionRetryMessage.isBlank()) message = "A autorização expirou. Faça a validação novamente."
    }

    // Reavaliação local durante toda a sessão, com intervalo imprevisível (15–45 s): não deixa uma janela
    // fixa para instrumentar entre as checagens. Falhou: a interface é desmontada e uma nova validação com
    // o Worker passa a ser obrigatória. O refresh de licença a cada 5 min continua no efeito acima.
    LaunchedEffect(authorized) {
        if (!authorized) return@LaunchedEffect
        while (true) {
            delay(15_000L + kotlin.random.Random.nextLong(30_000L))
            val trusted = withContext(Dispatchers.Default) {
                com.example.security.IntegrityGuard.recheckAndEnforce(context)
            }
            if (!trusted) {
                com.example.data.logs.AppLogStore.error("license", "Integridade não confirmada durante a sessão")
                LicenseClient.invalidateIntegritySession(context)
                remoteConfirmed = false
                authorized = false
                grantDeadline = null
                sessionRetryMessage = ""
                message = "A integridade da instalação não pôde ser confirmada. Faça a validação novamente."
                break
            }
        }
    }

    // Fresh authorization is published synchronously by acceptFresh. A stale
    // Activity's side effect may only release the exact current model grant.
    SideEffect {
        val previous=gate.published
        if (previous != null && !SessionPolicy.keepPublishedOverlay(
                GameSpaceSession.ownsCurrent(previous,grantRevision), authorized && remoteConfirmed,
                updates.required != null || updates.unavailable,
                policyReadyNow() && sessionRetryMessage.isNotBlank() && !gate.retryTemporary)) {
            gate.clearPublished()
        }
    }

    val entryPending = checkedEntry != foregroundEntry || restoring || !policyChecked || updates.checking
    val freshInteraction = SessionPolicy.allowInteraction(grantDeadline?.remainingMs() ?: 0L,
        policyReady, authorized && remoteConfirmed && sameSession && gate.grantKeyFingerprint != null &&
            GameSpaceSession.ownsCurrent(grantDeadline,grantRevision) &&
            GameSpaceSession.activityAccess(grantRevision),
        entryPending || offline || sessionRetryMessage.isNotBlank())
    val entryBlocked = !freshInteraction && !retained
    if (authorized && gate.commercialAccess != CommercialAccess.ACTIVE) {
        // Never compose the protected Home beneath a commercial screen.
        // A signed purchase verdict may remain visible during a transient
        // refresh, but cannot authorize cloud or Game Space. Unknown status
        // is a neutral retry, never an offer inferred from network failure.
        val confirmedPurchase = sameSession && remoteConfirmed && gate.commercialAccess.requiresPurchase &&
            (grantDeadline?.remainingMs() ?: 0L) > 0L && updates.required == null && !updates.unavailable &&
            !(updates.failed && !updates.temporaryFailure)
        if (confirmedPurchase) {
            val reason = when (gate.commercialAccess) {
                CommercialAccess.TRIAL_EXHAUSTED -> CommercialAccessView.Reason.TRIAL_EXHAUSTED
                CommercialAccess.PLAN_EXPIRED -> CommercialAccessView.Reason.PLAN_EXPIRED
                else -> error("Purchase verdict unavailable")
            }
            CommercialAccessScreen(reason, isSystemInDarkTheme(), Modifier.fillMaxSize(),
                onPurchaseOpening = { gate.purchaseReturnPending = true })
        } else if (offline || (policyFailed && !isOnline(context))) {
            SessionBlockedNotice { OfflineNotice(retrying, onRetry = { retryRequests++ }) }
        } else if (policyFailed) {
            UpdateNotice(updates) { policyChecked = false; policyAttempt++ }
        } else if (sessionRetryMessage.isNotBlank() && !restoring) {
            SessionBlockedNotice { SessionRetryNotice(sessionRetryMessage, retrying) { retryRequests++ } }
        } else opening()
        BackHandler { (context as? android.app.Activity)?.finish() }
        return
    }
    if (authorized) {
        val mayPresentPublicHome = ProvisionalHomeNavigation.eligible(
            gate.priorHome, grantDeadline?.session != null, authorized, sameSession,
            grantDeadline?.remainingMs() ?: 0L, policyReadyNow()
        )
        val waitingPresentation: (@Composable () -> Unit)? = if (mayPresentPublicHome) ({
            // Route handoff is armed only after this presentation really composes.
            SideEffect { provisionalRoutePending = true }
            val failure = cloudState.hasFailure || offline || sessionRetryMessage.isNotBlank()
            val paused = !failure && !cloudState.busy && cloudState.active == null &&
                cloudState.message.isNotBlank()
            publicHome(ProvisionalHomePresentation(
                provisionalRoute, { provisionalRoute = it }, failure,
                cloudState.busy || (remoteConfirmed && cloudState.active != null), paused, remoteConfirmed,
                retry = {
                    if (!com.example.cloud.CloudUpdateCoordinator.retry(context)) {
                        checkedEntry = -1L
                        retryRequests++
                    }
                }
            ))
        }) else null
        val provisionalPresentation = grantDeadline?.session != null && !remoteConfirmed && sameSession &&
            (grantDeadline?.remainingMs() ?: 0L) > 0L && policyReadyNow() && !offline && sessionRetryMessage.isBlank()
        if (waitingPresentation != null && (!remoteConfirmed || cloudState.active == null)) {
            // Installed UI only; never instantiate a module while provisional.
            waitingPresentation()
            return
        }
        if (provisionalPresentation) {
            val retry: () -> Unit = {
                if (!com.example.cloud.CloudUpdateCoordinator.retry(context)) { checkedEntry = -1L; retryRequests++ }
            }
            // Existing base presentation only; never instantiate CloudUiHost
            // while its signed session is provisional.
            if (cloudState.hasFailure) SessionBlockedNotice { SessionRetryNotice(cloudState.message,false,retry) }
            else if (cloudState.finalValidation) FinalValidationNotice(cloudState)
            else CloudOpeningNotice(cloudState.copy(active=null,message=cloudState.message.ifBlank {
                "KEY confirmada. Verificando a integridade antes de liberar os recursos."
            }),onRetry=retry)
            return
        }
        if (cloudState.active == null && !entryBlocked) {
            // The first license succeeded, but the required UI module has not
            // been installed. Keep the existing gate and progress, not a second Home.
            val retryCloud: () -> Unit = {
                if (!com.example.cloud.CloudUpdateCoordinator.retry(context)) {
                    sessionRetryMessage = "A sessão precisa ser confirmada novamente."
                    retryRequests++
                }
            }
            if (cloudState.finalValidation) {
                FinalValidationNotice(cloudState)
            } else if (cloudState.cachedValidation || cloudState.total == 0) {
                // A cache or a server confirmation without a measured transfer
                // is not a download. Reuse the existing opening and retry UI,
                // while preserving the authorization and integrity gate.
                if (!cloudState.busy && cloudState.message.isNotBlank()) {
                    if (cloudState.hasFailure) SessionBlockedNotice {
                        SessionRetryNotice(cloudState.message, false, retryCloud)
                    } else CloudOpeningNotice(cloudState, onRetry = retryCloud)
                } else opening()
            } else CloudOpeningNotice(cloudState, onRetry = retryCloud)
            return
        }
        // Keep a live signed process's Home available on foreground return;
        // only cold, expired, revoked or definitively blocked sessions hide it.
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (!entryBlocked) placeable.place(0, 0)
                }
            }) {
                if (cloudState.active != null && (!invalidation.commercialCheck || sameSession) &&
                    !deferredCommercialCheck && (grantDeadline?.session == null || remoteConfirmed)) {
                    content(!entryBlocked,
                        provisionalRoute.takeIf { !entryBlocked && mayPresentPublicHome && provisionalRoutePending },
                        waitingPresentation.takeIf { !entryBlocked },
                        { provisionalRoutePending = false },
                        { route -> provisionalRoute = route })
                }
            }
            if (entryBlocked) when {
                policyFailed && !isOnline(context) -> SessionBlockedNotice {
                    OfflineNotice(retrying = false, onRetry = { policyChecked = false; policyAttempt++ })
                }
                policyFailed -> UpdateNotice(updates) { policyChecked = false; policyAttempt++ }
                offline -> SessionBlockedNotice {
                    OfflineNotice(retrying = retrying, onRetry = { retryRequests++ })
                }
                sessionRetryMessage.isNotBlank() -> SessionBlockedNotice {
                    SessionRetryNotice(sessionRetryMessage, retrying) { retryRequests++ }
                }
                else -> opening()
            }
        }
        BackHandler(enabled = entryBlocked) { (context as? android.app.Activity)?.finish() }
        return
    }

    if (!offline && entryPending && !activating && !lookingUp) {
        opening()
        return
    }
    if (sessionRetryMessage.isNotBlank()) {
        SessionBlockedNotice {
            SessionRetryNotice(sessionRetryMessage, retrying) { retryRequests++ }
        }
        return
    }

    val hasVisibleError = message.isNotBlank()
    LaunchedEffect(hasVisibleError) {
        if (hasVisibleError) useScrollableForm = true
    }
    // Keep the Rust verification animation for an intentional submit. Render
    // every denial in the Android scrollable form, not a fixed-height canvas.
    if (RustKeyUi.available && !offline &&
        (activating || (!useScrollableForm && !hasVisibleError))
    ) {
        val colors = MaterialTheme.colorScheme
        val themeColors = intArrayOf(
            colors.background.toArgb(),
            colors.onBackground.toArgb(),
            colors.onSurfaceVariant.toArgb(),
            colors.primary.toArgb(),
            colors.onPrimary.toArgb(),
            colors.error.toArgb(),
            colors.outline.toArgb(),
            colors.surfaceVariant.toArgb()
        )
        val rustScene = if (activating) RustKeyUi.SCENE_VERIFY else RustKeyUi.SCENE_KEY
        Box(Modifier.fillMaxSize().background(colors.background)) {
            AndroidView(
                factory = { ctx -> RustKeyView(ctx) },
                modifier = Modifier.fillMaxSize().imePadding(),
                update = { view ->
                    view.onKeyChanged = { value ->
                        licenseKey = value.uppercase().take(100)
                        if (message.isNotEmpty()) message = ""
                    }
                    view.onSubmit = { activate() }
                    view.bind(rustScene, verifyStep, lookingUp, "", themeColors, licenseKey)
                }
            )
        }
        return
    }

    val presentation = remember { StartupPresentation.current(context) }
    val phase = when {
        offline -> GatePhase.Offline
        activating -> GatePhase.Activating
        else -> GatePhase.Form
    }

    val formScroll = rememberScrollState()
    LaunchedEffect(message, formScroll.maxValue) {
        if (message.isNotBlank() && formScroll.maxValue in 1 until Int.MAX_VALUE) {
            formScroll.scrollTo(formScroll.maxValue)
        }
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .displayCutoutPadding()
                .imePadding()
                .verticalScroll(formScroll)
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Crossfade(
                targetState = phase,
                animationSpec = tween(presentation.keyPhaseFadeMs),
                label = "license-gate-phase"
            ) { current ->
                Column(
                    modifier = if (current == GatePhase.Form) Modifier.padding(horizontal = 8.dp).widthIn(max = presentation.keyWidthDp.dp).fillMaxWidth() else Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (current == GatePhase.Offline) {
                        OfflineNotice(retrying = retrying, onRetry = { retryRequests++ })
                    } else {
                        Text(
                            text = if (current == GatePhase.Activating) stringResource(com.example.R.string.integrity_verification_title) else "Ativação",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (current == GatePhase.Form) "Informe sua chave de licença\npara liberar o aplicativo." else stringResource(com.example.R.string.integrity_verification_opening_caption),
                            style = if (current == GatePhase.Form) MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp) else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(22.dp))
                        when (current) {
                            GatePhase.Activating -> {
                                // Keep the existing Compose fallback for devices where
                                // the Rust library is unavailable. Match the visual
                                // hierarchy without changing the reported progress.
                                Surface(
                                    modifier = Modifier.widthIn(max = presentation.keyWidthDp.dp).fillMaxWidth(),
                                    shape = RoundedCornerShape(presentation.keyCardRadiusDp.dp),
                                    color = colorResource(com.example.R.color.zy_bg_root),
                                    contentColor = colorResource(com.example.R.color.zy_text_hi)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(
                                                progress = { animatedProgress / 100f },
                                                modifier = Modifier.fillMaxSize(),
                                                strokeWidth = 6.dp,
                                                color = colorResource(com.example.R.color.zy_accent)
                                            )
                                            Text(
                                                text = "$animatedProgress%",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = progressMessage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "Mantenha o aplicativo aberto.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colorResource(com.example.R.color.zy_text_soft),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            else -> {
                                OutlinedTextField(
                                    value = licenseKey,
                                    onValueChange = {
                                        licenseKey = it.uppercase().take(100)
                                        if (message.isNotEmpty()) message = ""
                                    },
                                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Chave de licença" },
                                    placeholder = { Text("Chave de licença") },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                        unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f),
                                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f)
                                    ),
                                    leadingIcon = { Icon(Icons.Rounded.VpnKey, contentDescription = null) },
                                    singleLine = true,
                                    readOnly = lookingUp,
                                    isError = message.isNotBlank(),
                                    shape = RoundedCornerShape(presentation.keyButtonRadiusDp.dp),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { activate() })
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { activate() },
                                    enabled = licenseKey.isNotBlank() && !lookingUp,
                                    shape = RoundedCornerShape(presentation.keyButtonRadiusDp.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(presentation.keyButtonHeightDp.dp)
                                ) {
                                    if (lookingUp) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Text("Consultando chave…", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                        }
                                    } else {
                                        Text("Continuar", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = message.isNotBlank(),
                            enter = fadeIn(tween(presentation.keyErrorEnterMs)) + expandVertically(tween(presentation.keyErrorEnterMs)),
                            exit = fadeOut(tween(presentation.keyErrorExitMs)) + shrinkVertically(tween(presentation.keyErrorExitMs))
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(Modifier.height(14.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                                ) {
                                    Text(
                                        text = message,
                                        softWrap = true,
                                        maxLines = Int.MAX_VALUE,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                                com.example.data.logs.StartupLogCopy()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CloudOpeningNotice(
    state: com.example.cloud.CloudUpdateState,
    onReopen: (() -> Unit)? = null,
    reopenEnabled: Boolean = true,
    onRetry: () -> Unit
) {
    val context = LocalContext.current
    val presentation = remember { StartupPresentation.current(context) }
    // A first installation has no executable Home to show yet. Use one calm
    // preparation view, including when a transfer is temporarily paused.
    val background = colorResource(com.example.R.color.zy_bg_0)
    val card = colorResource(com.example.R.color.zy_bg_root)
    val accent = colorResource(com.example.R.color.zy_accent)
    val accentFill = colorResource(com.example.R.color.zy_accent_fill)
    val onAccent = colorResource(com.example.R.color.zy_on_accent)
    val strong = colorResource(com.example.R.color.zy_text_hi)
    val soft = colorResource(com.example.R.color.zy_text_soft)
    val readyToReopen = onReopen != null
    val validating = state.finalValidation && !readyToReopen
    // Final validation has no measured download percentage or retry action.
    // Reuse this original preparation card when the Rust renderer is unavailable,
    // keeping the actual coordinator stage, not a fabricated transfer.
    val paused = !readyToReopen && !validating && !state.busy && state.message.isNotBlank()
    val knownSize = !validating && state.totalBytes > 0L
    val target = if (knownSize) (state.bytes.toDouble() / state.totalBytes).toFloat().coerceIn(0f, 1f) else 0f
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = target, animationSpec = tween(presentation.cloudProgressMs, easing = LinearOutSlowInEasing),
        label = "cloud-download-progress"
    )
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val entrance by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = tween(presentation.cloudEntranceMs, easing = LinearOutSlowInEasing), label = "cloud-preparation-entry"
    )
    val caption = if (readyToReopen) "Os arquivos foram verificados. Reabra o aplicativo para continuar."
    else state.message.ifBlank {
        if (knownSize && state.bytes == state.totalBytes && state.completed < state.total)
            "Conferindo a integridade dos arquivos baixados."
        else "Preparando os componentes autorizados do aplicativo."
    }
    Column(
        Modifier.fillMaxSize().background(background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(Modifier.widthIn(max = presentation.cloudWidthDp.dp).fillMaxWidth().alpha(entrance),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_zayon_mark),
                    contentDescription = null, tint = accent, modifier = Modifier.size(25.dp)
                )
                Text("GUARLY", color = soft, letterSpacing = 2.sp, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(24.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(presentation.cloudCardRadiusDp.dp),
                color = card,
                border = androidx.compose.foundation.BorderStroke(1.dp, strong.copy(alpha = .14f))
            ) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.Start) {
                    Text(if (readyToReopen) "Instalação concluída" else if (validating) "Validação final" else "Preparando o aplicativo", color = strong,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (!validating) {
                        Spacer(Modifier.height(8.dp))
                        Text(caption, color = soft, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (validating) stringResource(com.example.R.string.integrity_verification_stage,
                            RustKeyUi.STEP_COUNT, RustKeyUi.STEP_COUNT)
                        else if (readyToReopen) "Verificação concluída" else if (paused) "Download pausado" else "Download", color = soft,
                            style = MaterialTheme.typography.labelMedium)
                        if (knownSize) {
                            Text("${(target * 100).toInt()}%", color = accent,
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val track = strong.copy(alpha = .12f)
                    if (knownSize || paused || readyToReopen) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { if (readyToReopen) 1f else progress }, modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = accentFill, trackColor = track
                        )
                    } else {
                        androidx.compose.material3.LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = accentFill, trackColor = track
                        )
                    }
                    if (!validating) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (knownSize) "${state.completed} de ${state.total} arquivos verificados"
                            else if (readyToReopen) "Arquivos verificados" else "Aguardando os componentes disponíveis",
                            color = soft, style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (readyToReopen) {
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = { onReopen?.invoke() }, enabled = reopenEnabled,
                            shape = RoundedCornerShape(14.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = accentFill, contentColor = onAccent),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("REABRIR O APP") }
                    } else if (paused) {
                        // Optional action; temporary failures retry without a
                        // tap, and a held runtime trial retains deliberate recovery.
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onRetry, shape = RoundedCornerShape(14.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = accentFill, contentColor = onAccent),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Continuar agora") }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(if (readyToReopen) "O aplicativo está pronto para reabrir."
                else if (validating) "Mantenha o aplicativo aberto."
                else "Pode fechar o aplicativo. O progresso salvo será aproveitado na próxima entrada.",
                color = soft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp))
            if (paused && state.hasFailure) {
                Spacer(Modifier.height(8.dp))
                MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = soft)) {
                    com.example.data.logs.StartupLogCopy()
                }
            }
        }
    }
}

@Composable
private fun FinalValidationNotice(state: com.example.cloud.CloudUpdateState) {
    // Read the same renderer health state as the KEY screen. The scene is
    // presentation-only: no input, no simulated success, no security actions.
    if (RustKeyUi.available) {
        val colors = MaterialTheme.colorScheme
        val themeColors = intArrayOf(
            colors.background.toArgb(), colors.onBackground.toArgb(),
            colors.onSurfaceVariant.toArgb(), colors.primary.toArgb(),
            colors.onPrimary.toArgb(), colors.error.toArgb(),
            colors.outline.toArgb(), colors.surfaceVariant.toArgb()
        )
        Box(Modifier.fillMaxSize().background(colors.background)) {
            AndroidView(
                factory = { ctx -> RustKeyView(ctx) },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.bind(RustKeyUi.SCENE_VERIFY, RustKeyUi.STEP_COUNT - 1, false, "", themeColors, "")
                }
            )
        }
    } else CloudOpeningNotice(state, onRetry = {})
}

@Composable
private fun SessionBlockedNotice(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .systemBarsPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        content()
    }
}

@Composable
private fun SessionRetryNotice(message: String, retrying: Boolean, onRetry: () -> Unit) {
    val context = LocalContext.current
    val presentation = remember { StartupPresentation.current(context) }
    Text("Não foi possível validar a sessão", style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    Text(message, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))
    Button(onClick = onRetry, enabled = !retrying,
        shape = RoundedCornerShape(presentation.sessionButtonRadiusDp.dp), modifier = Modifier.fillMaxWidth().height(presentation.sessionButtonHeightDp.dp)) {
        if (retrying) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.size(10.dp))
        }
        Text("Tentar novamente")
    }
    com.example.data.logs.StartupLogCopy()
}

@Composable
private fun OfflineNotice(retrying: Boolean, onRetry: () -> Unit) {
    val context = LocalContext.current
    val presentation = remember { StartupPresentation.current(context) }
    val primary = MaterialTheme.colorScheme.primary
    val pulse = rememberInfiniteTransition(label = "offline-pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.55f,
        animationSpec = infiniteRepeatable(tween(presentation.offlinePulseMs, easing = LinearOutSlowInEasing), RepeatMode.Restart),
        label = "offline-ring-scale"
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.38f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(presentation.offlinePulseMs, easing = LinearOutSlowInEasing), RepeatMode.Restart),
        label = "offline-ring-alpha"
    )
    val waitingAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(presentation.offlineWaitingMs), RepeatMode.Reverse),
        label = "offline-waiting-alpha"
    )

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(132.dp)) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .scale(ringScale)
                .alpha(ringAlpha)
                .background(primary, CircleShape)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(88.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(40.dp)
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    Text(
        text = "Sem conexão",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Conecte-se ao Wi‑Fi ou aos dados móveis para validar sua licença e abrir o app.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(14.dp))
    Text(
        text = if (retrying) "Verificando conexão..." else "Continuo sozinho assim que a rede voltar",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.alpha(if (retrying) 1f else waitingAlpha)
    )
    Spacer(Modifier.height(22.dp))
    Button(
        onClick = onRetry,
        enabled = !retrying,
        shape = RoundedCornerShape(presentation.sessionButtonRadiusDp.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(presentation.sessionButtonHeightDp.dp)
    ) {
        if (retrying) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Text("Tentar novamente", fontWeight = FontWeight.SemiBold)
        }
    }
    com.example.data.logs.StartupLogCopy()
}

@Composable
private fun NeutralOpening() {
    val context = LocalContext.current
    val presentation = remember { StartupPresentation.current(context) }
    Box(
        modifier = Modifier.fillMaxSize()
            .background(colorResource(com.example.R.color.zy_bg_0))
            .systemBarsPadding().displayCutoutPadding()
            .padding(horizontal = 22.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        var showIndicator by remember { mutableStateOf(false) }
        var slow by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(250)
            showIndicator = true
            delay(14_750L)
            slow = true
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.NeutralOpening", "Abertura aguardando conclusão")
        }
        AnimatedVisibility(visible = showIndicator, enter = fadeIn(tween(presentation.neutralShowFadeMs)), exit = fadeOut(tween(presentation.neutralHideFadeMs))) {
            Column(
                modifier = Modifier.widthIn(max = presentation.neutralWidthDp.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(38.dp),
                    color = colorResource(com.example.R.color.zy_accent),
                    strokeWidth = 4.dp
                )
                Text(
                    stringResource(com.example.R.string.integrity_verification_title),
                    color = colorResource(com.example.R.color.zy_text_hi),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (slow) "A abertura está demorando mais que o esperado."
                        else stringResource(com.example.R.string.integrity_verification_opening_caption),
                    color = colorResource(com.example.R.color.zy_text_soft),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

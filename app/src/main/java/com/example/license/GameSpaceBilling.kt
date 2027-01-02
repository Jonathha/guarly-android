package com.example.license

import android.content.Context
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import com.example.data.games.PlaytimeCollector
import android.provider.Settings
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.example.ui.zayon.gamespace.GameSpaceActivity
import com.example.ui.zayon.jv4
import com.zayon.optimize.overlay.PanelAttempt
import java.util.UUID
import java.util.function.IntConsumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import com.example.data.logs.AppLogStore

/** One signed FF debit per game launch, including retries after a lost response. */
class GameSpaceBilling(private val activity: GameSpaceActivity) {
    private companion object {
        val ownership = GameSpaceLaunchOwnership()
        val settlement = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val preparationMutex = Mutex()
    }

    private val context by lazy { activity.applicationContext }
    private val pending by lazy { context.getSharedPreferences("ff_pending_starts", Context.MODE_PRIVATE) }
    @Volatile private var active: GameSpaceLaunchOwnership.Attempt? = null
    @Volatile private var admittedRevision = -1L
    @Volatile private var ticket: GameSpaceStartPermit.Admission? = null
    @Volatile private var slot = ""

    private var balanceJob: Job? = null
    private var prefetchJob: Job? = null
    private val prefetchGeneration = AtomicLong()
    private val preparedBilling = PreparedBillingAdmission<CreditsClient.GameSpaceAdmissionResult>()
    private var dispatchingAttempt: GameSpaceLaunchOwnership.Attempt? = null

    fun showBalance(view: TextView) {
        view.setOnClickListener { WalletSheet.show(activity) }
        balanceJob?.cancel()
        balanceJob = activity.lifecycleScope.launch {
            CreditsClient.cacheUpdates.collectLatest {
                val wallet = withContext(Dispatchers.IO) { CreditsClient.readCached(context) }
                if (wallet?.unlimited == true) {
                    view.text = "∞  Ilimitado"
                    val end = wallet.planEndsAt ?: return@collectLatest
                    delay(end - System.currentTimeMillis())
                }
                view.text = "${wallet?.balance ?: "—"}  ·  ${CreditsClient.GAME_SPACE_COST} por início"
            }
        }
    }

    private fun message(text: String) = activity.showLaunchIssue(text)

    private fun readinessIssue(): String? = when {
        activity.v0 || activity.isFinishing || activity.isDestroyed -> "Game Space fechado"
        !activity.t0 -> "Game Space em segundo plano"
        !activity.hasSessionAccess() -> "sessão ainda não confirmada"
        !Settings.canDrawOverlays(activity) -> "permissão de sobreposição ausente"
        else -> null
    }

    private fun ready() = readinessIssue() == null

    /** Prepare only the existing no-debit billing reservation for the game
     * explicitly selected to open this Activity. No launch, graphics, overlay
     * or other Game Space operation is dispatched by this method. */
    fun prefetchBilling(target: String?) {
        if (target.isNullOrBlank() || !ready() || activity.w0 || prefetchJob?.isActive == true ||
            !PlaytimeCollector.hasUsageAccess(context)) return
        cancelBillingPrefetch()
        val generation = prefetchGeneration.get()
        val revision = GameSpaceSession.revision()
        prefetchJob = activity.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    preparationMutex.withLock {
                        fun current() = generation == prefetchGeneration.get() && ProcessForegroundEntries.isForeground() &&
                            activity.hasSessionAccess() && GameSpaceSession.revision() == revision
                        if (!current() || context.packageManager.getLaunchIntentForPackage(target) == null) return@withLock
                        val key = LicenseStorage.readLicenseKey(context) ?: return@withLock
                        val name = CreditsClient.scope(key)+":"+target
                        // Never reconcile a dispatched/ambiguous start here. The
                        // prefetch is strictly a zero-debit prepare, not settlement.
                        if (pending.getBoolean("$name:sent",false) || pending.getLong("$name:dispatch",0L) != 0L) return@withLock
                        val id = pending.getString(name,null) ?: UUID.randomUUID().toString()
                        if (!pending.edit().putString(name,id).commit() || !current()) return@withLock
                        val result = CreditsClient.consumeGameSpace(context,target,id,key)
                        if (result.expired && pending.getString(name,null) == id && !pending.getBoolean("$name:sent",false) && pending.getLong("$name:dispatch",0L) == 0L) { pending.edit().remove(name).remove("$name:receipt").remove("$name:cost").commit(); return@withLock }
                        val permit = result.admission ?: return@withLock
                        if (!result.result.ok || !permit.isUnexpired() || !current() ||
                            LicenseStorage.readLicenseKey(context) != key || pending.getString(name,null) != id ||
                            pending.getBoolean("$name:sent",false) || pending.getLong("$name:dispatch",0L) != 0L) return@withLock
                        preparedBilling.store(PreparedBillingAdmission.Scope(name,revision,id,generation),result,permit::isUnexpired)
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Optional prefetch failure falls back to the existing explicit tap path. */ }
        }
    }

    fun cancelBillingPrefetch() {
        prefetchGeneration.incrementAndGet()
        prefetchJob?.cancel()
        prefetchJob = null
        preparedBilling.clear()
    }

    fun authorize(target: String, proceed: Runnable) {
        // A duplicate call must not replace the active attempt's notice or unlock its button.
        if (activity.w0) {
            AppLogStore.info("billing", "Game Space não iniciado: preparação anterior em andamento ($target)")
            return
        }
        val initialIssue = readinessIssue()
        if (initialIssue != null) {
            AppLogStore.warn("billing", "Game Space não iniciado: $initialIssue ($target)")
            activity.setStartEnabled(true)
            if (activity.v0 || activity.isFinishing || activity.isDestroyed || !activity.t0) {
                activity.clearLaunchProgress()
                return
            }
            message(if (!activity.hasSessionAccess())
                "Sessão ainda não confirmada. Volte à tela inicial e tente novamente."
            else "Ative a permissão de sobreposição para iniciar o Game Space.")
            return
        }
        if (!PlaytimeCollector.hasUsageAccess(context)) {
            AppLogStore.warn("billing", "Game Space não iniciado: acesso aos dados de uso ausente ($target)")
            activity.setStartEnabled(true)
            message("Ative o acesso a dados de uso para confirmar a abertura do jogo.")
            activity.startActivity(PlaytimeCollector.usageAccessIntent())
            return
        }
        val attempt = ownership.acquire()
        if (attempt == null) {
            AppLogStore.warn("billing", "Game Space não iniciado: pedido anterior ainda em andamento")
            activity.setStartEnabled(true)
            message("Aguarde a confirmação do início anterior.")
            return
        }
        active = attempt
        val sessionRevision = GameSpaceSession.revision()
        activity.w0 = true
        if (!activity.setStartEnabled(false)) {
            // Presentation failed before any signed request was sent. Release
            // this reservation; a failed cloud view must not own the next start.
            attempt.finishIfUnprepared()
            activity.w0 = false
            activity.clearLaunchProgress()
            return
        }
        ticket = null
        val progressShown = activity.showLaunchProgress()
        val presentationIssue = readinessIssue()
        if (!progressShown || presentationIssue != null) {
            attempt.finishIfUnprepared()
            if (active === attempt) {
                activity.w0 = false
                activity.setStartEnabled(true)
                activity.clearLaunchProgress()
                if (progressShown && presentationIssue != null && activity.t0 &&
                    !activity.isFinishing && !activity.isDestroyed) {
                    message("Início interrompido: $presentationIssue. Tente novamente.")
                }
            }
            return
        }
        AppLogStore.milestone("billing", "Game Space solicitando autorização de início ($target)")
        var bodyStarted = false
        val job = activity.lifecycleScope.launch {
            bodyStarted = true
            try {
                val response = withContext(Dispatchers.IO) { request(target, sessionRevision) }
                val permit = response.admission
                if (activity.v0 || activity.isFinishing || activity.isDestroyed) {
                    AppLogStore.info("billing", "Game Space fechado antes da confirmação ($target)")
                    return@launch
                }
                activity.J()
                val issue = when {
                    GameSpaceSession.revision() != sessionRevision -> "sessão mudou durante a solicitação"
                    permit == null -> "autorização assinada ausente"
                    !permit.isUnexpired() -> "autorização de início expirada"
                    else -> readinessIssue()
                }
                when {
                    response.result.insufficientCredits -> {
                        AppLogStore.warn("billing", "Game Space não iniciado: créditos insuficientes")
                        activity.clearLaunchProgress()
                        WalletSheet.show(activity)
                    }
                    !response.result.ok -> {
                        // Detailed signed-request stage logs stay in CreditsClient;
                        // do not write the raw server message/credentials here.
                        AppLogStore.warn("billing", "Game Space não iniciado: autorização não confirmada; " +
                            "repetível=${response.result.retryable} ($target)")
                        message(response.result.message)
                    }
                    issue != null -> {
                        AppLogStore.warn("billing", "Game Space não iniciado: $issue ($target)")
                        message("Início interrompido: $issue. Tente novamente.")
                    }
                    else -> if (attempt.markPrepared()) {
                        admittedRevision = sessionRevision
                        ticket = permit
                        AppLogStore.milestone("billing", "Game Space autorização de início confirmada")
                    } else {
                        AppLogStore.info("billing", "Game Space pedido cancelado antes da preparação ($target)")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                com.example.data.logs.AppLogStore.error("billing", "Falha ao confirmar início para $target", error)
                if (ready()) message("Não foi possível confirmar o início. Tente novamente.")
            } finally {
                attempt.finishIfUnprepared()
                if (active === attempt) {
                    activity.w0 = false
                    if (ticket == null) {
                        activity.setStartEnabled(true)
                        activity.clearLaunchProgress()
                    }
                }
            }
            if (ticket != null) {
                try {
                    proceed.run()
                } catch (error: RuntimeException) {
                    cancelPrepared()
                    AppLogStore.error("billing", "Falha ao iniciar preparação local do jogo $target", error)
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        message("Não foi possível preparar o jogo. Tente novamente.")
                    }
                } catch (error: LinkageError) {
                    cancelPrepared()
                    AppLogStore.error("billing", "Falha ao iniciar preparação local do jogo $target", error)
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        message("Não foi possível preparar o jogo. Tente novamente.")
                    }
                }
            }
        }
        // A lifecycle cancellation before the coroutine body starts also releases its own reservation.
        job.invokeOnCompletion {
            attempt.finishIfUnprepared()
            activity.runOnUiThread {
                if (!bodyStarted && active === attempt) {
                    activity.w0 = false
                    activity.setStartEnabled(true)
                    activity.clearLaunchProgress()
                }
            }
        }
    }

    private fun unavailable(text: String) = CreditsClient.GameSpaceAdmissionResult(
        CreditsClient.Result(false, null, null, "Indisponível", text), null)

    private suspend fun request(target: String, sessionRevision: Long): CreditsClient.GameSpaceAdmissionResult =
        preparationMutex.withLock { requestLocked(target, sessionRevision) }

    private suspend fun requestLocked(target: String, sessionRevision: Long): CreditsClient.GameSpaceAdmissionResult {
        if (context.packageManager.getLaunchIntentForPackage(target) == null) {
            AppLogStore.warn("billing", "Game Space não iniciado: jogo sem atividade de início ($target)")
            return unavailable("O jogo não está disponível para abrir.")
        }
        val key = LicenseStorage.readLicenseKey(context) ?: return unavailable("Ative uma chave válida primeiro.")
        slot = CreditsClient.scope(key) + ":" + target
        fun sameSession() = activity.hasSessionAccess() && GameSpaceSession.revision() == sessionRevision &&
            LicenseStorage.readLicenseKey(context) == key
        if (!sameSession()) return unavailable("Sessão ainda não confirmada. Tente novamente.")
        val dispatchedAt = pending.getLong("$slot:dispatch", 0L)
        if (dispatchedAt > 0L && !pending.getBoolean("$slot:sent", false)) {
            if (foreground(target, dispatchedAt)) {
                check(pending.edit().putBoolean("$slot:sent", true).commit())
            } else if (System.currentTimeMillis() - dispatchedAt < 15000L) {
                AppLogStore.info("billing", "Game Space aguardando confirmação de abertura de $target")
                return unavailable("Aguarde a confirmação do início anterior.")
            } else {
                check(pending.edit().remove("$slot:dispatch").commit())
            }
        }
        if (pending.getBoolean("$slot:sent", false)) {
            if (!sameSession()) return unavailable("A sessão mudou durante a solicitação. Tente novamente.")
            val previousId = checkNotNull(pending.getString(slot, null))
            val previous = reconcile(slot, target, previousId, key)
                ?: return CreditsClient.GameSpaceAdmissionResult(
                    CreditsClient.Result(false, null, null, "Game Space",
                        "Cobrança ainda não confirmada. Tente novamente."), null)
            if (!previous.canPrepareAfterReconcile()) return previous
            if (previous.expired) AppLogStore.info("billing", "Game Space: tentativa anterior encerrada pelo servidor; preparando novo início de $target")
            if (!sameSession()) return unavailable("A sessão mudou durante a solicitação. Tente novamente.")
        }
        // Only a completed settlement or an expired unsent attempt clears the old ID. Preparing this tap costs nothing.
        val id = pending.getString(slot, null) ?: UUID.randomUUID().toString()
        check(pending.edit().putString(slot, id).commit())
        if (sameSession() && !pending.getBoolean("$slot:sent",false) && pending.getLong("$slot:dispatch",0L)==0L)
            preparedBilling.take(PreparedBillingAdmission.Scope(slot,sessionRevision,id,prefetchGeneration.get()))?.let { return it }
        fun unsent() = !pending.getBoolean("$slot:sent", false) && pending.getLong("$slot:dispatch", 0L) == 0L
        suspend fun prepare(requestId: String): CreditsClient.GameSpaceAdmissionResult {
            currentCoroutineContext().ensureActive()
            if (!sameSession()) return unavailable("A sessão mudou durante a solicitação. Tente novamente.")
            return CreditsClient.consumeGameSpace(context, target, requestId, key)
        }
        var response = prepare(id)
        // Retrying a lost prepare response uses the same durable attempt ID;
        // it never dispatches a game or debits credits.
        if (response.result.retryable && !response.expired && unsent() && sameSession()) {
            AppLogStore.info("billing", "Game Space repetindo preparação pendente de $target")
            response = prepare(id)
        }
        if (response.expired && unsent()) {
            AppLogStore.info("billing", "Game Space recuperando tentativa expirada não despachada de $target")
            // A fresh ID is safe only because the exact old prepare was closed
            // by the server and no opening/dispatch was recorded locally.
            check(pending.edit().remove(slot).remove("$slot:receipt").remove("$slot:cost").commit())
            currentCoroutineContext().ensureActive()
            if (!sameSession()) return unavailable("A sessão mudou durante a solicitação. Tente novamente.")
            val freshId = UUID.randomUUID().toString()
            check(pending.edit().putString(slot, freshId).commit())
            response = prepare(freshId)
            if (response.expired && unsent()) {
                check(pending.edit().remove(slot).remove("$slot:receipt").remove("$slot:cost").commit())
            }
        }
        return response
    }

    // Query only the short dispatch window. Never send usage history to the server.
    @Suppress("DEPRECATION")
    private fun foreground(target: String, start: Long): Boolean {
        val service = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val events = service.queryEvents(start, minOf(System.currentTimeMillis() + 1, start + 15000L)) ?: return false
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND &&
                event.packageName == target && event.timeStamp >= start) return true
        }
        return false
    }

    private fun reconcile(name: String, target: String, id: String, key: String): CreditsClient.GameSpaceAdmissionResult? {
        val receipt = pending.getString("$name:receipt", null)?.takeIf { it.isNotBlank() } ?: return null
        val cost = pending.getInt("$name:cost", -1).takeIf { it == 0 || it == CreditsClient.GAME_SPACE_COST }
        val response = CreditsClient.consumeGameSpace(context, target, id, key, receipt, cost)
        if (!response.result.ok && !response.expired && !response.result.insufficientCredits) return null
        val cleared = pending.edit().remove(name).remove("$name:receipt").remove("$name:cost").remove("$name:sent").remove("$name:dispatch").commit()
        return response.takeIf { cleared }
    }

    fun cancelPrepared() {
        val attempt = active ?: return
        if (!attempt.cancelBeforeDispatch() || active !== attempt) return
        ticket = null
        GameSpaceActivity.launchingOverlay = false
        activity.setStartEnabled(true)
        activity.clearLaunchProgress()
    }

    fun beginGraphicsPreparation(): Boolean = active?.beginGraphics() == true

    fun canPrepareGraphics(): Boolean = active?.canPrepareGraphics() == true &&
        ticket?.isUnexpired() == true && activity.hasSessionAccess() &&
        GameSpaceSession.revision() == admittedRevision &&
        LicenseStorage.readLicenseKey(context)?.let { slot == CreditsClient.scope(it) + ":" + ticket?.target } == true

    fun finishGraphicsPreparation() { active?.finishGraphics() }

    fun graphicsCompletion(): Runnable {
        val attempt = active
        return Runnable { attempt?.finishGraphics() }
    }

    // Only the UI dispatch itself needs the main thread. Vault I/O and the
    // durable receipt commit must finish before Android can receive the intent.
    fun launchGame(target: String, completed: IntConsumer) {
        // Ownership is still held until IO, dispatch and (where applicable)
        // the asynchronous graphics cleanup/settlement have all completed.
        val attempt = active
        val permit = ticket
        val launchRevision = admittedRevision
        val name = slot
        if (attempt != null && dispatchingAttempt === attempt) {
            // The active dispatch owns its sole completion/graphics callback.
            AppLogStore.info("billing", "Game Space já está despachando ($target)")
            return
        }
        val issue = when {
            GameSpaceSession.revision() != launchRevision -> "sessão mudou durante a preparação"
            permit == null -> "autorização assinada ausente"
            !permit.isUnexpired() -> "autorização de início expirada"
            permit.target != target -> "jogo diferente do autorizado"
            else -> readinessIssue()
        }
        if (issue != null || permit == null) {
            cancelPrepared()
            if (active === attempt) {
                if (ticket === permit) ticket = null
                activity.w0 = false
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.setStartEnabled(true)
                    activity.clearLaunchProgress()
                }
            }
            reportDispatchDenied(target, issue ?: "autorização indisponível")
            completed.accept(0)
            return
        }
        if (attempt?.beginDispatch() != true) {
            AppLogStore.warn("billing", "Game Space não despachado: pedido já encerrado ou em andamento ($target)")
            cancelPrepared()
            completed.accept(0)
            return
        }

        dispatchingAttempt = attempt
        activity.w0 = true
        // Start undispatched on the caller's main thread to install the
        // cancellation/finalization path before yielding to the IO dispatcher.
        activity.lifecycleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var record: GameSpaceDispatchRecord? = null
            var mayHaveDispatched = false
            var result = 0
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val localKey = LicenseStorage.confirmDispatchKey(context)
                    val prepareIssue = when {
                        localKey == null || name != CreditsClient.scope(localKey.key) + ":" + target -> "licença mudou"
                        pending.getString(name, null) != permit.requestId -> "pedido pendente não corresponde à autorização"
                        !permit.isUnexpired() -> "autorização de início expirada"
                        GameSpaceSession.revision() != launchRevision || active !== attempt || ticket !== permit ||
                            !LicenseStorage.isDispatchKeyCurrent(localKey.proof) -> "sessão mudou durante a preparação"
                        else -> null
                    }
                    if (prepareIssue != null || localKey == null) PreparedDispatch(null, 0L, prepareIssue)
                    else {
                        val marker = GameSpaceDispatchRecord(pending, name, permit.requestId)
                        record = marker
                        val started = System.currentTimeMillis()
                        if (!marker.record(permit.receipt, permit.cost, started)) {
                            PreparedDispatch(null, 0L, "gravação do pedido falhou")
                        } else PreparedDispatch(localKey, started, null)
                    }
                }
                val localKey = prepared.key
                val deniedBeforeStart = prepared.issue ?: when {
                    localKey == null -> "licença ausente ou alterada"
                    active !== attempt || ticket !== permit ||
                        GameSpaceSession.revision() != launchRevision -> "sessão mudou durante a preparação"
                    !permit.isUnexpired() -> "autorização de início expirada"
                    !LicenseStorage.isDispatchKeyCurrent(localKey.proof) -> "licença mudou"
                    else -> readinessIssue()
                }
                if (deniedBeforeStart != null || localKey == null) {
                    reportDispatchDenied(target, deniedBeforeStart ?: "autorização indisponível")
                    return@launch
                }

                // Preserve the original fresh permit/session/permissions guard
                // before overlay attachment and startActivity. KEY replacement
                // and revocation invalidate its opaque vault witness immediately.
                ticket = null
                val app = context
                var dispatchIssue: String? = null
                result = jv4.g(activity, target, {
                    val denied = when {
                        !permit.isUnexpired() -> "autorização de início expirada"
                        GameSpaceSession.revision() != launchRevision -> "sessão mudou durante a preparação"
                        !activity.hasSessionAccess() -> "sessão não confirmada"
                        !PlaytimeCollector.hasUsageAccess(app) -> "sem acesso aos dados de uso"
                        !LicenseStorage.isDispatchKeyCurrent(localKey.proof) -> "licença ausente ou alterada"
                        app.packageManager.getLaunchIntentForPackage(target) == null -> "jogo sem atividade de início"
                        else -> null
                    }
                    if (denied != null) {
                        dispatchIssue = denied
                        AppLogStore.warn("billing", "GameSpaceBilling.launchGame: $denied ($target)")
                    }
                    denied == null
                }, { mayHaveDispatched = true })
                if (result != 0) {
                    settleDispatched(attempt, target, localKey.key, name, permit, prepared.started, launchRevision)
                } else {
                    // jv4 may return 0 after startActivity itself threw. Only a
                    // return before the intent boundary proves it was unsent.
                    if (mayHaveDispatched) {
                        AppLogStore.warn("billing", "Abertura não confirmada após despacho; pedido preservado ($target)")
                    } else if (dispatchIssue == null) AppLogStore.error("billing", "Falha ao abrir o jogo $target")
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        message(dispatchIssue?.let { "Início interrompido: $it. Tente novamente." }
                            ?: "Falha ao abrir o jogo. Tente novamente.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: RuntimeException) {
                reportUnexpectedDispatchFailure(target, error)
            } catch (error: LinkageError) {
                reportUnexpectedDispatchFailure(target, error)
            } finally {
                // If the IO commit completed but an Activity stopped/expired
                // before startActivity, remove only our exact unsent marker.
                // Do not erase a receipt if Android might have opened the game.
                // Keep the parent dispatcher in this NonCancellable scope;
                // otherwise returning from an IO cleanup can skip UI finalization.
                withContext(NonCancellable) {
                    if (!mayHaveDispatched && record != null) {
                        withContext(Dispatchers.IO) {
                            try {
                                if (record?.clearUnsent() == false) {
                                    AppLogStore.warn("billing", "Não foi possível limpar o início não despachado ($target)")
                                }
                            } catch (error: Exception) {
                                AppLogStore.warn("billing", "Limpeza do início não despachado adiada ($target)", error)
                            }
                        }
                    }
                    attempt.finishPreparation()
                    if (dispatchingAttempt === attempt) dispatchingAttempt = null
                    if (active === attempt) {
                        if (ticket === permit) ticket = null
                        activity.w0 = false
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            activity.setStartEnabled(true)
                            activity.clearLaunchProgress()
                        }
                    }
                    completed.accept(result)
                }
            }
        }
    }

    private class PreparedDispatch(val key: LicenseStorage.DispatchKey?, val started: Long, val issue: String?)

    private fun reportDispatchDenied(target: String, issue: String) {
        AppLogStore.warn("billing", "Game Space não despachado: $issue ($target)")
        if (!activity.isDestroyed && !activity.isFinishing) {
            message("Início interrompido: $issue. Tente novamente.")
        }
    }

    private fun reportUnexpectedDispatchFailure(target: String, error: Throwable) {
        AppLogStore.error("billing", "Falha inesperada ao despachar $target", error)
        if (!activity.isFinishing && !activity.isDestroyed) {
            message("Não foi possível confirmar a abertura. Verifique o início do jogo antes de tentar novamente.")
        }
    }

    private fun settleDispatched(
        attempt: GameSpaceLaunchOwnership.Attempt,
        target: String,
        key: String,
        name: String,
        permit: GameSpaceStartPermit.Admission,
        started: Long,
        launchRevision: Long
    ) {
        val panel = PanelAttempt.current
        attempt.beginSettlement()
        attempt.finishPreparation()
        val settlementJob = try { settlement.launch {
            try {
                for (attempt in 1..15) {
                    delay(1000)
                    if (foreground(target, started)) {
                        panel?.gameOpened()
                        GameSpaceSession.noteGameOpened(launchRevision, target)
                        check(pending.edit().putBoolean("$name:sent", true).commit())
                        break
                    }
                }
                if (!pending.getBoolean("$name:sent", false)) {
                    AppLogStore.warn("billing", "Game Space sem evento de abertura confirmado para $target")
                    return@launch
                }
                repeat(3) {
                    if (reconcile(name, target, permit.requestId, key) != null) return@launch
                    // Back off only between attempts. After the last failure
                    // the durable receipt remains pending for the next launch.
                    if (it < 2) delay(1500L shl it)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                com.example.data.logs.AppLogStore.warn("billing", "Reconciliação adiada para $target", error)
                // The next launch reconciles the durable attempt.
            } finally {
                attempt.finishSettlement()
            }
        } } catch (error: RuntimeException) {
            attempt.finishSettlement()
            AppLogStore.warn("billing", "Reconciliação adiada para $target", error)
            return
        }
        settlementJob.invokeOnCompletion { attempt.finishSettlement() }
    }
}

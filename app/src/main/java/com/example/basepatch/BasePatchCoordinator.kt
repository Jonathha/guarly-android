package com.example.basepatch

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.data.logs.AppLogStore
import com.example.security.IntegrityGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The installed bootstrap is always a valid fallback. This independent
 * updater never grants a KEY or loads a protected UI module. */
internal object BasePatchCoordinator {
    private const val CHECK_INTERVAL_MS = 180_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val localLock = Any()
    private val runtimeLock = Any()
    private val pollingLock = Any()
    private data class Local(val installation: BasePatchInstallation, val store: BasePatchStore)
    private data class Selection(val local: Local, val snapshot: BasePatchSnapshot)

    @Volatile private var local: Local? = null
    @Volatile private var prepared = false
    @Volatile private var pinned: Selection? = null
    private val consumerFiles = mutableMapOf<String, File?>()
    private var refreshJob: Job? = null
    private var polling = false
    private var lastRequest = -1L
    private var lastFailure: String? = null

    private fun local(context: Context): Local {
        local?.let { return it }
        synchronized(localLock) {
            local?.let { return it }
            val installation = BasePatchInstallation.read(context.applicationContext)
            return Local(installation,BasePatchStore.forInstallation(context,installation)).also { local = it }
        }
    }

    /** Only local verification. MainActivity invokes on IO after the existing
     * trusted installation check and before displaying KEY. No network is
     * awaited. A clean first installation immediately pins the embedded base. */
    internal fun prepareCached(context: Context) {
        synchronized(runtimeLock) {
            if (prepared) return
            prepared = true
            try {
                if (!BasePatchStore.hasCachedState(context)) return
                val current = local(context)
                pinned = current.store.selectForProcess()?.let { Selection(current,it) }
            } catch (failure: Exception) {
                pinned = null
                AppLogStore.warn("basepatch","Correção local em cache indisponível; usando OB instalada")
            }
        }
    }

    fun prepareAfterIntegrity(context: Context) {
        val app = context.applicationContext
        prepareCached(app)
        // The caller already performs trusted preparation on IO. Pin the
        // small data-only presentation before the first Compose draw.
        StartupPresentation.current(app)
        // The initial trusted integrity check used the installed vocabulary.
        // Pin the signed local observation only after that check succeeded.
        IntegritySignals.prepareAfterIntegrity(app)
        requestRefresh(app)
        synchronized(pollingLock) {
            if (polling) return
            polling = true
        }
        // Process lifecycle, not Activity onResume. Returning from background
        // may refresh once after cooldown; internal navigation does not.
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) requestRefresh(app)
            })
        }
        scope.launch {
            while (true) {
                delay(CHECK_INTERVAL_MS)
                if (foreground()) requestRefresh(app)
            }
        }
    }

    private suspend fun foreground(): Boolean = withContext(Dispatchers.Main) {
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }

    private fun reportFailure(message: String) {
        if (lastFailure != message) AppLogStore.warn("basepatch",message)
        lastFailure = message
    }

    private fun requestRefresh(context: Context) {
        synchronized(pollingLock) {
            val now = SystemClock.elapsedRealtime()
            if (refreshJob?.isActive == true || (lastRequest >= 0 && now - lastRequest < CHECK_INTERVAL_MS)) return
            lastRequest = now
            refreshJob = scope.launch {
                var attempt = 0
                while (true) {
                    try {
                        val current = local(context)
                        val result = BasePatchSynchronizer(current.installation,current.store).refresh(
                            pinned?.snapshot?.manifest?.revisionId, { local === current }, {
                                IntegrityGuard.isTrusted(context)
                            }
                        )
                        when (result) {
                            BasePatchResult.STAGED -> {
                                lastFailure = null
                                AppLogStore.milestone("basepatch","Correção local verificada para a próxima abertura")
                            }
                            BasePatchResult.REJECTED -> reportFailure("Componente local incompatível; mantendo OB válida")
                            BasePatchResult.HELD -> reportFailure("Revisão local não selecionável; mantendo última base utilizável")
                            else -> lastFailure = null // unchanged/unavailable are ordinary states
                        }
                        return@launch
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        reportFailure("Atualização local não concluída: ${failure.javaClass.simpleName}")
                        val wait = BasePatchRetryPolicy.delayMs(failure, ++attempt) ?: return@launch
                        delay(wait)
                        // The active transfer may finish in background. Do not
                        // issue a series of fresh checks while the app is idle.
                        if (!foreground()) return@launch
                    }
                }
            }
        }
    }

    private fun file(id: String, kind: String): File? = synchronized(runtimeLock) {
        if (id !in BasePatchSlots.ids || BasePatchSlots.kind(id) != kind) return@synchronized null
        // A consumer reached before trusted preparation: retain embedded base
        // for this entire process, even if a background transfer later finishes.
        if (!prepared) prepared = true
        if (consumerFiles.containsKey(id)) return@synchronized consumerFiles[id]
        val selected = pinned
        val entry = selected?.snapshot?.manifest?.applicable?.find { it.id == id }
        val file = if (selected == null || entry == null || !entry.changed) null else {
            try {
                selected.local.store.openForAttempt(selected.snapshot,entry)
            } catch (failure: Exception) {
                AppLogStore.warn("basepatch","Componente local não confirmado antes do carregamento")
                null
            }
        }
        consumerFiles[id] = file
        file
    }

    fun verifiedNativeFile(id: String): File? = file(id,BasePatchSlots.NATIVE)
    fun verifiedDataFile(id: String): File? = file(id,BasePatchSlots.DATA)

    private fun result(id: String, kind: String, successful: Boolean) = synchronized(runtimeLock) {
        if (id !in BasePatchSlots.ids || BasePatchSlots.kind(id) != kind || consumerFiles[id] == null)
            return@synchronized
        val selected = pinned ?: return@synchronized
        val entry = selected.snapshot.manifest.applicable.find { it.id == id } ?: return@synchronized
        try {
            if (successful) selected.local.store.loaded(selected.snapshot,entry)
            else {
                // Do not switch already loaded peers or attempt a second native
                // library here. The consumer handles its safe local fallback;
                // the next process chooses the previous working revision.
                consumerFiles[id] = null
                selected.local.store.rejected(selected.snapshot,entry)
                AppLogStore.warn("basepatch","Componente local recusado pelo carregador; recuperação preparada")
            }
        } catch (failure: Exception) {
            AppLogStore.warn("basepatch","Não foi possível registrar o resultado da correção local")
        }
    }

    fun reportNativeLoaded(id: String) = result(id,BasePatchSlots.NATIVE,true)
    fun rejectNative(id: String) = result(id,BasePatchSlots.NATIVE,false)
    fun reportDataLoaded(id: String) = result(id,BasePatchSlots.DATA,true)
    fun rejectData(id: String) = result(id,BasePatchSlots.DATA,false)
}

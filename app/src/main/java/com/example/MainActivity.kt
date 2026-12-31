package com.example

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.logs.AppLogStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.IntegrityDiagnosticScreen
import com.example.ui.zayon.DisplayResolutionApplier

class MainActivity : ComponentActivity() {
    private companion object {
        // Rotation/recreation must not start a second blocking cold-start JNI scan.
        val integrityStart = Mutex()
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.example.ui.zayon.zayonSettingsContext(newBase))
    }

    private var zayonRequestOverlayPermission: (() -> Unit)? = null
    // Native intent delivery only. The cloud Home consumes this after its
    // existing confirmed-session/engine-ready gate and invokes openActivation.
    private var pendingActivationRequest by mutableStateOf(false)

    private fun acceptActivationIntent(source: Intent?) {
        if (source?.getBooleanExtra("com.zayon.optimize.OPEN_PAIR", false) == true) {
            source.removeExtra("com.zayon.optimize.OPEN_PAIR")
            pendingActivationRequest = true
        }
    }

    fun hasPendingActivationRequest(): Boolean = pendingActivationRequest

    fun consumeActivationRequest(): Boolean {
        if (!pendingActivationRequest) return false
        pendingActivationRequest = false
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptActivationIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("pendingActivationRequest", pendingActivationRequest)
    }

    private var trusted by mutableStateOf(false)
    private var integrityPending by mutableStateOf(true)
    private var integritySlow by mutableStateOf(false)
    private var integrityJob: Job? = null

    private fun checkInstallation() {
        if (integrityJob?.isActive == true) return
        integrityPending = true
        integritySlow = false
        val app = applicationContext
        integrityJob = lifecycleScope.launch {
            val started = android.os.SystemClock.elapsedRealtime()
            AppLogStore.milestone("app", "Verificação de integridade iniciada")
            val diagnostic = launch {
                delay(15_000L)
                integritySlow = true
                AppLogStore.warn("app", "Verificação de integridade ainda não concluída")
            }
            try {
                // The native guard scans mapped executable pages and takes a mutex.
                // Never make Android's first draw or the resume event wait on JNI.
                val result = integrityStart.withLock {
                    withContext(Dispatchers.IO) {
                        val integrityStarted = android.os.SystemClock.elapsedRealtime()
                        com.example.security.IntegrityGuard.isTrusted(app).also { valid ->
                            AppLogStore.diagnostic("startup", "MainActivity.localIntegrity", if (valid) "Concluída" else "Recusada",
                                android.os.SystemClock.elapsedRealtime() - integrityStarted)
                            // Revoke even if the Activity is recreated while the native
                            // check is completing. An invalid result cannot publish a grant.
                            if (!valid) {
                                AppLogStore.critical("app", "Integridade da instalação não confirmada")
                                com.example.license.LicenseClient.invalidateIntegritySession(app)
                            } else {
                                // Bind the previously verified local patch generation before
                                // loading any KEY/update presentation component in this process.
                                // No network request is awaited; the APK remains the fallback.
                                val preparationStarted = android.os.SystemClock.elapsedRealtime()
                                runCatching {
                                    com.example.basepatch.BasePatchCoordinator.prepareAfterIntegrity(app)
                                }.onSuccess {
                                    AppLogStore.diagnostic("startup", "MainActivity.localPreparation", "Concluída",
                                        android.os.SystemClock.elapsedRealtime() - preparationStarted)
                                }.onFailure {
                                    AppLogStore.warn("local-update", "Não foi possível preparar correções locais; usando a base instalada", it)
                                    AppLogStore.diagnostic("startup", "MainActivity.localPreparation", "Falhou; base instalada mantida",
                                        android.os.SystemClock.elapsedRealtime() - preparationStarted)
                                }
                            }
                        }
                    }
                }
                trusted = result
                if (result) {
                    AppLogStore.milestone("app", "Integridade confirmada em ${android.os.SystemClock.elapsedRealtime() - started}ms")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // A failed local diagnostic must never open the license gate or
                // leave a previously published session active.
                trusted = false
                AppLogStore.error("app", "Falha na verificação de integridade", error)
                withContext(Dispatchers.IO) {
                    runCatching { com.example.license.LicenseClient.invalidateIntegritySession(app) }
                        .onFailure { AppLogStore.error("app", "Falha ao invalidar a sessão", it) }
                }
            } finally {
                diagnostic.cancel()
                integrityPending = false
                integritySlow = false
            }
        }
    }

    fun setOverlayPermissionHandler(handler: (() -> Unit)?) {
        zayonRequestOverlayPermission = handler
    }

    fun requestGameSpaceOverlayPermission() {
        runOnUiThread {
            val handler = zayonRequestOverlayPermission
            if (handler != null) {
                handler.invoke()
            } else {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }

    fun showZayonToast(message: String) {
        runOnUiThread {
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private var firstResume = true

    override fun onResume() {
        super.onResume()
        if (firstResume) firstResume = false
        else {
            AppLogStore.info("app", "MainActivity onResume")
            // The license gate now validates real process foreground entries, including
            // integrity, and its periodic local check is retained. Do not duplicate
            // those checks on internal activity/permission-return transitions.
            if (!trusted) checkInstallation()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val creationStarted = android.os.SystemClock.elapsedRealtime()
        super.onCreate(savedInstanceState)
        pendingActivationRequest = savedInstanceState?.getBoolean("pendingActivationRequest") ?: false
        acceptActivationIntent(intent)
        com.example.data.logs.AppLogStore.install(applicationContext)
        com.example.license.IntegrityReportQueue.start(applicationContext)
        AppLogStore.diagnostic("startup", "MainActivity.onCreate", "Abertura iniciada")
        checkInstallation()
        lifecycleScope.launch(Dispatchers.IO) {
            AppLogStore.recordPreviousProcessExits(applicationContext)
            // Restore/reconcile an interrupted display override even after a
            // normal process restart (not just after reboot or APK update).
            // This does not authorize the Game Space or bypass the license gate.
            try {
                if (DisplayResolutionApplier.needsRecovery(applicationContext)) {
                    DisplayResolutionApplier.b(applicationContext)
                }
            } catch (failure: RuntimeException) {
                AppLogStore.warn("resolution", "Não foi possível iniciar a recuperação da resolução", failure)
            } catch (failure: LinkageError) {
                AppLogStore.warn("resolution", "Recuperação da resolução indisponível", failure)
            }
            // Other already-applied effects also survive an interrupted process.
            try {
                com.zayon.optimize.overlay.OverlayService.recoverPending(applicationContext)
            } catch (failure: RuntimeException) {
                AppLogStore.warn("overlay", "Não foi possível iniciar a recuperação pendente", failure)
            } catch (failure: LinkageError) {
                AppLogStore.warn("overlay", "Recuperação pendente indisponível", failure)
            }
        }
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Box(Modifier.fillMaxSize()) {
                    if (trusted && !integrityPending) {
                        com.example.license.LicenseGate { remoteConfirmed, initialRoute, waitingPresentation, onInitialRouteApplied, onActiveRouteChanged ->
                            com.example.cloud.ui.CloudUiHost(remoteConfirmed = remoteConfirmed,
                                initialRoute = initialRoute, waitingPresentation = waitingPresentation,
                                onInitialRouteApplied = onInitialRouteApplied,
                                onActiveRouteChanged = onActiveRouteChanged)
                        }
                    } else if (integrityPending && !integritySlow) {
                        Box(
                            Modifier.fillMaxSize()
                                .background(androidx.compose.ui.res.colorResource(R.color.zy_bg_0)),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = androidx.compose.ui.res.colorResource(R.color.zy_accent)
                            )
                        }
                    } else {
                        IntegrityDiagnosticScreen(
                            message = getString(if (integrityPending) R.string.startup_integrity_slow else R.string.gs_integrity_failed),
                            onRetry = if (integrityPending) null else ({ checkInstallation() }),
                            onClose = { finish() },
                            showLogs = !integrityPending
                        )
                    }
                }
            }
        }
        AppLogStore.diagnostic("startup", "MainActivity.setContent", "Conteúdo solicitado",
            android.os.SystemClock.elapsedRealtime() - creationStarted)
    }
}

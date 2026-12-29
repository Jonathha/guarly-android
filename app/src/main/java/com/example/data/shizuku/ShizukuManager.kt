package com.example.data.shizuku

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicInteger

class ShizukuManager(private val context: Context) {

    private val _status = MutableStateFlow(ShizukuStatus.DISCONNECTED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private companion object {
        // Request codes are process-wide in Shizuku, not scoped to a ViewModel.
        val nextRequestCode = AtomicInteger(1000)
    }

    private var initialized = false
    private var pendingRequest: Int? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        synchronized(this) {
            if (initialized) updateStatus()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        synchronized(this) {
            if (initialized) {
                pendingRequest = null
                updateStatus()
            }
        }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        synchronized(this) {
            if (initialized && requestCode == pendingRequest) {
                pendingRequest = null
                // A callback may outlive its Binder. Publish the current grant, not the old result.
                updateStatus()
            }
        }
    }

    @Synchronized
    fun initialize() {
        if (initialized) return
        initialized = true
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (failure: RuntimeException) {
            com.example.data.logs.AppLogStore.warn("shizuku", "Não foi possível registrar observadores: ${failure.javaClass.simpleName}")
            cleanup()
        }
        updateStatus()
    }

    @Synchronized
    fun cleanup() {
        if (!initialized) return
        initialized = false
        pendingRequest = null
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionListener) }
    }

    @Synchronized
    fun updateStatus() {
        val previous = _status.value
        val current = queryCurrentStatus()
        _status.value = current
        if (previous != current) {
            if (current == ShizukuStatus.CONNECTED)
                com.example.data.logs.AppLogStore.milestone("shizuku", "Acesso Shizuku conectado")
            else if (previous == ShizukuStatus.CONNECTED)
                com.example.data.logs.AppLogStore.warn("shizuku", "Acesso Shizuku perdido: $current")
        }
    }

    fun queryCurrentStatus(): ShizukuStatus {
        return try {
            when {
                !Shizuku.pingBinder() -> if (isShizukuInstalled()) {
                    ShizukuStatus.DISCONNECTED
                } else {
                    ShizukuStatus.UNAVAILABLE
                }
                // The FF command path requires a modern grant, as does the Guarly router.
                Shizuku.isPreV11() -> ShizukuStatus.UNAVAILABLE
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuStatus.CONNECTED
                else -> ShizukuStatus.NO_PERMISSION
            }
        } catch (_: RuntimeException) {
            ShizukuStatus.DISCONNECTED
        }
    }

    @Synchronized
    fun requestPermission(requestCode: Int = nextRequestCode.incrementAndGet()) {
        if (!initialized || pendingRequest != null) return
        try {
            if (queryCurrentStatus() == ShizukuStatus.NO_PERMISSION) {
                pendingRequest = requestCode
                Shizuku.requestPermission(requestCode)
            } else {
                updateStatus()
            }
        } catch (failure: RuntimeException) {
            com.example.data.logs.AppLogStore.warn("shizuku", "Solicitação de permissão falhou: ${failure.javaClass.simpleName}")
            pendingRequest = null
            updateStatus()
        }
    }

    private fun isShizukuInstalled(): Boolean {
        return try {
            val pm = context.packageManager
            pm.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun execute(
        command: String,
        timeoutMs: Long = ShizukuProcessHelper.DEFAULT_TIMEOUT_MS
    ): CommandResult {
        return ShizukuProcessHelper.executeShell(command, timeoutMs)
    }
}

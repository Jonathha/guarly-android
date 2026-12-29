package com.example

import android.app.Application
import android.content.Context
import com.example.data.logs.AppLogStore
import com.example.security.DeviceCompatibility

/**
 * Install diagnostics before activities, receivers and services use them.
 * The release compatibility check runs before diagnostics and provider startup.
 */
class GuarlyApplication : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        DeviceCompatibility.closeUnsupportedRelease(base)
    }

    override fun onCreate() {
        super.onCreate()
        // The internal handoff process must never share the main process's
        // rotating diagnostics files, including on Android 24–27.
        val processName = if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
            else runCatching {
                getSystemService(android.app.ActivityManager::class.java)?.runningAppProcesses
                    ?.firstOrNull { it.pid == android.os.Process.myPid() }?.processName
            }.getOrNull() ?: runCatching {
                java.io.File("/proc/self/cmdline").inputStream().use { stream ->
                    val bytes = ByteArray(256)
                    val count = stream.read(bytes)
                    if (count <= 0) null else {
                        val end = (0 until count).firstOrNull { bytes[it] == 0.toByte() } ?: count
                        String(bytes, 0, end, Charsets.UTF_8)
                    }
                }
            }.getOrNull()
        if (processName == "$packageName:install_restart") return
        try {
            AppLogStore.install(this)
            Thread({
                try {
                    AppLogStore.recordPreviousProcessExits(applicationContext)
                } catch (_: Throwable) {
                    // Diagnostics cannot make startup fail.
                }
            }, "guarly-exit-diagnostics").apply {
                isDaemon = true
                start()
            }
        } catch (_: Throwable) {
            // MainActivity retains the existing idempotent installation path.
        }
    }
}

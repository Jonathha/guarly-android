package com.example.license

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks the application, not the MainActivity. ProcessLifecycleOwner already
 * coalesces activity transitions and configuration changes; no app-specific
 * cooldown or grace period is imposed on the license check. Main thread only. */
internal object ProcessForegroundEntries : DefaultLifecycleObserver {
    private val tracker = ForegroundEntryTracker()
    private val mutableEntry = MutableStateFlow(0L)
    val entry = mutableEntry.asStateFlow()
    private var registered = false
    private var backgroundAt: Long? = null
    private val mutableForeground = MutableStateFlow(false)
    val foreground = mutableForeground.asStateFlow()
    internal fun isForeground(): Boolean = mutableForeground.value

    fun register() {
        if (registered) return
        registered = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        val now = android.os.SystemClock.elapsedRealtime()
        val next = tracker.onStart()
        mutableForeground.value = true
        GameSpaceSession.onProcessForeground()
        val away = backgroundAt?.let { now - it }
        mutableEntry.value = next
        backgroundAt = null
        com.example.data.logs.AppLogStore.info("license",
            "Processo em primeiro plano: entrada=$next pid=${android.os.Process.myPid()}" +
                (away?.let { " segundoPlano=${it}ms" } ?: ""))
    }

    override fun onStop(owner: LifecycleOwner) {
        tracker.onStop()
        mutableForeground.value = false
        backgroundAt = android.os.SystemClock.elapsedRealtime()
        com.example.data.logs.AppLogStore.info("license",
            "Processo em segundo plano: entrada=${mutableEntry.value} pid=${android.os.Process.myPid()}")
    }
}

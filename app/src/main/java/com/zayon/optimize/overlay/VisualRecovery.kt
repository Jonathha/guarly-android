package com.zayon.optimize.overlay

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.cloud.CloudUpdateCoordinator
import com.example.cloud.ui.CloudUiRuntime
import com.example.data.logs.AppLogStore
import com.example.license.AppUpdateClient
import com.example.license.CommercialAccess
import com.example.license.GameSpaceSession
import com.example.license.LicenseClient
import com.example.license.ProcessForegroundEntries
import com.example.license.RequiredUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object VisualRecovery {
    private fun prefs(context: Context) = context.getSharedPreferences("overlay_visual_recovery", 0)

    @JvmStatic fun forget(context: Context) {
        val store = prefs(context)
        if (store.contains("target")) store.edit().clear().commit()
    }

    @JvmStatic fun remember(context: Context, target: String?, expanded: Boolean, since: Long) {
        if (Build.VERSION.SDK_INT < 30 || target.isNullOrBlank()) return
        if (!GameSpaceSession.confirmed()) return forget(context)
        prefs(context).edit().putString("target", target).putBoolean("expanded", expanded)
            .putInt("pid", Process.myPid()).putLong("visible", System.currentTimeMillis())
            .putLong("since", since).apply()
    }

    // Only Android's null-intent restart reaches this path. No alarm, launch or retry service.
    @JvmStatic fun begin(service: OverlayService): Job =
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val game = restore(service)
                while (isActive && service.visualAllowed()) {
                    delay(1000)
                    if (!service.visualAllowed() || !withContext(Dispatchers.IO) { game.visible() }) break
                }
            } catch (failure: Exception) {
                if (isActive) AppLogStore.warn("overlay", "Recuperação visual encerrada: ${failure.javaClass.simpleName}")
            } catch (failure: LinkageError) {
                AppLogStore.error("overlay", "Módulo visual indisponível", failure)
            } finally {
                if (isActive) service.finishVisual()
            }
        }

    private suspend fun restore(service: OverlayService): GameVisibility {
        check(Build.VERSION.SDK_INT >= 30)
        val app = service.applicationContext
        val store = prefs(app)
        val target = checkNotNull(store.getString("target", null))
        val expanded = store.getBoolean("expanded", false)
        val since = store.getLong("since", 0L)
        val pid = store.getInt("pid", 0)
        val visible = store.getLong("visible", 0L)
        val revision = GameSpaceSession.activityRevision()
        val manager = checkNotNull(app.getSystemService(ActivityManager::class.java))
        val game = GameVisibility(app, target, since)
        val policy = VisualRecoveryPolicy()
        check(store.edit().clear().commit())
        val loaded = withContext(Dispatchers.IO) {
            val exit = checkNotNull(manager.getHistoricalProcessExitReasons(null, 0, 16)
                .firstOrNull { it.processName == android.app.Application.getProcessName() })
            val memory = ActivityManager.MemoryInfo()
            val original = checkNotNull(LicenseClient.cachedGrantDeadline(app))
            check(VisualRecoveryPolicy.matches(exit.reason == ApplicationExitInfo.REASON_LOW_MEMORY,
                pid, exit.pid, visible, exit.timestamp, System.currentTimeMillis(), original.remainingMs()))
            val job = currentCoroutineContext().job
            fun current() = job.isActive && !ProcessForegroundEntries.isForeground() &&
                GameSpaceSession.activityRevision() == revision && Settings.canDrawOverlays(app) &&
                original.remainingMs() > 0
            suspend fun awaitMemory() {
                while (true) {
                    check(current() && game.visible())
                    manager.getMemoryInfo(memory)
                    if (!memory.lowMemory && memory.availMem > memory.threshold) return
                    delay(2000)
                }
            }
            awaitMemory()
            check(RequiredUpdate.checkPolicy(app) == null && current())
            awaitMemory()
            val result = LicenseClient.revalidateStored(app, stillCurrent = ::current)
            check(current() && result.success && result.commercialAccess == CommercialAccess.ACTIVE &&
                AppUpdateClient.checkLocalAccess(app).allowed)
            awaitMemory()
            // Never publish a Game Space start grant or replay a launch ticket.
            check(CloudUpdateCoordinator.acceptAuthorization(app, result, revision))
            while (CloudUpdateCoordinator.activeRevision(app) == null) {
                check(current() && game.visible() && !CloudUpdateCoordinator.state.value.hasFailure)
                delay(500)
            }
            awaitMemory()
            val active = checkNotNull(CloudUpdateCoordinator.activeRevision(app))
            CloudUiRuntime.load(app, active)
            while (true) {
                manager.getMemoryInfo(memory)
                when (policy.next(current(), game.visible(), Settings.canDrawOverlays(app),
                    CloudUpdateCoordinator.activeRevision(app)?.revisionId == active.revisionId,
                    memory.lowMemory, memory.availMem, memory.threshold)) {
                    VisualRecoveryPolicy.Decision.ATTACH -> break
                    VisualRecoveryPolicy.Decision.WAIT -> delay(1000)
                    else -> error("Recuperação cancelada")
                }
            }
            active.revisionId
        }
        currentCoroutineContext().ensureActive()
        service.attachVisual(expanded) {
            !ProcessForegroundEntries.isForeground() && revision == GameSpaceSession.activityRevision() &&
                Settings.canDrawOverlays(app) && CloudUpdateCoordinator.activeRevision(app)?.revisionId == loaded
        }
        return game
    }

    private class GameVisibility(val app: Context, val target: String, var since: Long) {
        private var resumed = false
        fun visible(): Boolean {
            val now = System.currentTimeMillis()
            if (!com.example.data.games.PlaytimeCollector.hasUsageAccess(app)) return false
            if (since <= 0 || since > now) return false
            val usage = app.getSystemService(UsageStatsManager::class.java) ?: return false
            val events = usage.queryEvents(since, now) ?: return false
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> resumed = event.packageName == target
                    UsageEvents.Event.ACTIVITY_PAUSED ->
                        if (event.packageName == target) resumed = false
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> resumed = false
                }
            }
            since = now
            return resumed
        }
    }
}

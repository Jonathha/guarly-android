package com.zayon.optimize.overlay

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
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
import com.example.license.LicenseStorage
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
        if (store.contains("target") && !store.edit().clear().commit())
            AppLogStore.warn("overlay", "Não foi possível invalidar o registro de recuperação visual")
    }

    @JvmStatic fun remember(context: Context, target: String?, expanded: Boolean, since: Long) {
        if (Build.VERSION.SDK_INT < 30 || target.isNullOrBlank()) return
        if (!GameSpaceSession.confirmed()) return forget(context)
        prefs(context).edit().putString("target", target).putBoolean("expanded", expanded)
            .putInt("pid", Process.myPid()).putLong("visible", System.currentTimeMillis())
            .putLong("since", since).remove("post_game").remove("terminalGrantFingerprint").apply()
    }

    // Written at the existing watcher's confirmed STOP (before diagnostics and
    // cleanup). It is a recovery witness, never an authorization. A null-intent
    // Android restart must prove our process exited for low memory, match the
    // original signed grant and obtain a fresh definitive cloud authorization.
    @JvmStatic fun rememberConfirmedExit(context: Context, target: String?, expanded: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < 30 || target.isNullOrBlank() || !GameSpaceSession.confirmed()) return false
        val digest = TerminalExitHandoff.fingerprint(LicenseStorage.readSignedGrant(context)) ?: return false
        val persisted = prefs(context).edit().clear().putString("target",target).putBoolean("expanded",expanded)
            .putInt("pid",Process.myPid()).putLong("visible",System.currentTimeMillis())
            .putString("terminalGrantFingerprint",digest).putBoolean("post_game",true).commit()
        if (!persisted) AppLogStore.warn("overlay", "Não foi possível persistir o encerramento confirmado")
        return persisted
    }

    // Only Android's null-intent restart reaches this path. No alarm, launch or retry service.
    @JvmStatic fun begin(service: OverlayService): Job =
        CoroutineScope(Dispatchers.Main).launch {
            try {
                if (prefs(service).getBoolean("post_game",false)) {
                    restoreAfterConfirmedExit(service)
                } else {
                    val game = restore(service)
                    while (isActive && service.visualAllowed()) {
                        delay(1000)
                        if (!service.visualAllowed() || !withContext(Dispatchers.IO) { game.visible() }) break
                    }
                }
            } catch (failure: Exception) {
                if (isActive) AppLogStore.warn("overlay", "Recuperação visual encerrada: ${failure.javaClass.simpleName}")
            } catch (failure: LinkageError) {
                AppLogStore.error("overlay", "Módulo visual indisponível", failure)
            } finally {
                if (isActive) service.finishVisual()
            }
        }

    /** One transition of the existing foreground service to its visual-only renderer.
     * Wait for safe memory and an allowed surface, never launch any Activity or game.
     * The ordinary process-death/game-visible recovery below is unchanged. */
    @JvmStatic fun beginAfterGameExit(service: OverlayService, expanded: Boolean, revision: Long): Job =
        CoroutineScope(Dispatchers.Main).launch {
            val app = service.applicationContext
            val policy = PostGameVisualRecoveryPolicy()
            val manager = app.getSystemService(ActivityManager::class.java)
            val active = CloudUpdateCoordinator.activeRevision(app)?.revisionId
            var allowedSurface = false
            fun authorized(): Boolean = active != null && GameSpaceSession.activityRevision() == revision &&
                GameSpaceSession.activityAccess(revision) && Settings.canDrawOverlays(app) &&
                CloudUpdateCoordinator.activeRevision(app)?.revisionId == active
            // A prior user-visible panel allows recovery on Guarly or the device's
            // default Home launcher only; never draw on an unrelated Activity.
            try {
                if (manager == null || !authorized()) return@launch
                val memory = ActivityManager.MemoryInfo()
                while (isActive && authorized()) {
                    allowedSurface = withContext(Dispatchers.IO) { postGameSurfaceAllowed(app) }
                    manager.getMemoryInfo(memory)
                    when(policy.next(authorized(),allowedSurface,memory.lowMemory,memory.availMem,memory.threshold)) {
                        PostGameVisualRecoveryPolicy.Decision.ATTACH -> {
                            service.attachVisual(expanded) { authorized() && allowedSurface }
                            forget(app) // one successful reattachment consumes the marker
                        }
                        PostGameVisualRecoveryPolicy.Decision.STOP -> break
                        else -> Unit
                    }
                    delay(1000)
                }
            } catch (failure: Exception) {
                if (isActive) AppLogStore.warn("overlay","Recuperação visual após jogo encerrada: ${failure.javaClass.simpleName}")
            } catch (failure: LinkageError) {
                AppLogStore.error("overlay","Apresentação visual indisponível",failure)
            } finally {
                if (isActive) service.finishVisual()
            }
        }

    private suspend fun restoreAfterConfirmedExit(service: OverlayService) {
        check(Build.VERSION.SDK_INT >= 30)
        val app=service.applicationContext
        val store=prefs(app)
        val target=store.getString("target",null)
        val expanded=store.getBoolean("expanded",false)
        val pid=store.getInt("pid",0)
        val recorded=store.getLong("visible",0L)
        val witness=store.getString("terminalGrantFingerprint",null)
        val revision=GameSpaceSession.activityRevision()
        check(store.edit().clear().commit())
        val manager=checkNotNull(app.getSystemService(ActivityManager::class.java))
        val memory=ActivityManager.MemoryInfo()
        val policy=PostGameVisualRecoveryPolicy()
        val prior=withContext(Dispatchers.IO) {
            check(!target.isNullOrBlank() && TerminalExitHandoff.sameGrant(witness,LicenseStorage.readSignedGrant(app)))
            val cached=checkNotNull(LicenseClient.cachedGrantDeadline(app))
            // The witness cannot be silently rebound to another signed session.
            check(TerminalExitHandoff.sameGrant(witness,LicenseStorage.readSignedGrant(app)))
            cached
        }
        val running=currentCoroutineContext().job
        fun current()=running.isActive && !ProcessForegroundEntries.isForeground() && revision==GameSpaceSession.activityRevision() &&
            Settings.canDrawOverlays(app) && prior.remainingMs()>0L
        val loaded=withContext(Dispatchers.IO) {
            val exit=checkNotNull(manager.getHistoricalProcessExitReasons(null,0,16).firstOrNull {
                it.processName==android.app.Application.getProcessName()
            })
            check(VisualRecoveryPolicy.matches(exit.reason==ApplicationExitInfo.REASON_LOW_MEMORY,pid,exit.pid,recorded,exit.timestamp,System.currentTimeMillis(),prior.remainingMs()))
            while(true){
                check(current())
                manager.getMemoryInfo(memory)
                if(!memory.lowMemory && memory.availMem>memory.threshold && postGameSurfaceAllowed(app))break
                delay(2000)
            }
            check(RequiredUpdate.checkPolicy(app)==null && current())
            check(TerminalExitHandoff.sameGrant(witness,LicenseStorage.readSignedGrant(app)))
            val result=LicenseClient.revalidateStored(app,stillCurrent=::current)
            check(current() && result.success && result.commercialAccess==CommercialAccess.ACTIVE && AppUpdateClient.checkLocalAccess(app).allowed)
            check(CloudUpdateCoordinator.acceptAuthorization(app,result,revision))
            while(CloudUpdateCoordinator.activeRevision(app)==null){check(current()&&!CloudUpdateCoordinator.state.value.hasFailure);delay(500)}
            val active=checkNotNull(CloudUpdateCoordinator.activeRevision(app))
            if(result.grant?.session!=null) {
                val definitive=checkNotNull(CloudUpdateCoordinator.definitiveSession.value)
                check(CloudUpdateCoordinator.ownsDefinitive(definitive,revision))
            }
            check(current())
            CloudUiRuntime.load(app,active)
            active.revisionId
        }
        var allowedSurface=false
        fun allowed()=current() && CloudUpdateCoordinator.activeRevision(app)?.revisionId==loaded
        while(current() && allowed()) {
            allowedSurface=withContext(Dispatchers.IO){postGameSurfaceAllowed(app)}
            manager.getMemoryInfo(memory)
            when(policy.next(allowed(),allowedSurface,memory.lowMemory,memory.availMem,memory.threshold)) {
                PostGameVisualRecoveryPolicy.Decision.ATTACH -> {
                    // Positive evidence of a later game resume invalidates an
                    // older terminal witness. A pause/stop is never used as
                    // evidence of death, and an unavailable UsageStats read
                    // does not authorize recovery.
                    check(withContext(Dispatchers.IO){terminalWitnessNotSuperseded(app,checkNotNull(target),recorded)})
                    service.attachVisual(expanded){allowed() && allowedSurface}
                }
                PostGameVisualRecoveryPolicy.Decision.STOP -> return
                else -> Unit
            }
            delay(1000)
        }
    }

    private fun terminalWitnessNotSuperseded(app: Context,target: String,recorded: Long): Boolean {
        val now=System.currentTimeMillis()
        if (recorded<=0L || recorded>now || !com.example.data.games.PlaytimeCollector.hasUsageAccess(app)) return false
        val usage=app.getSystemService(UsageStatsManager::class.java) ?: return false
        val events=usage.queryEvents(recorded,now) ?: return false
        val event=UsageEvents.Event()
        while(events.hasNextEvent()) {
            events.getNextEvent(event)
            if (TerminalExitHandoff.resumedAfter(target,event.packageName,event.eventType==UsageEvents.Event.ACTIVITY_RESUMED,
                    recorded,event.timeStamp)) return false
        }
        return true
    }

    private fun postGameSurfaceAllowed(app: Context): Boolean {
        if (app.getSystemService(PowerManager::class.java)?.isInteractive != true ||
            app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
        if (ProcessForegroundEntries.isForeground()) return true
        if (!com.example.data.games.PlaytimeCollector.hasUsageAccess(app)) return false
        val home = app.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.takeIf { it != "android" } ?: return false
        val usage = app.getSystemService(UsageStatsManager::class.java) ?: return false
        val now = System.currentTimeMillis()
        val events = usage.queryEvents((now-60_000L).coerceAtLeast(0L),now) ?: return false
        val event = UsageEvents.Event()
        var visible: String? = null
        while(events.hasNextEvent()) {
            events.getNextEvent(event)
            when(event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> visible = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> if(visible==event.packageName) visible=null
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,UsageEvents.Event.DEVICE_SHUTDOWN -> visible=null
            }
        }
        return visible == home || visible == app.packageName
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

package com.example.data.games

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.example.data.logs.AppLogStore
import com.example.license.GameSpaceSession
import kotlinx.coroutines.*

/** Only Guarly-launched sessions are eligible. No historical aggregate, catch-up
 * after process death, or server transfer. Persist completed intervals only. */
object ScopedPlaytime {
    private const val PREFS = "guarly_scoped_playtime_v1"
    private const val LAUNCH_WAIT_MS = 15_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var generation = 0L
    private var job: Job? = null
    private var newestLaunch = 0L
    private var stoppedAt = 0L

    fun minutes(context: Context, target: String): Long? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(target) && !PlaytimeCollector.hasUsageAccess(context)) return null
        return prefs.getLong(target, 0L).coerceAtLeast(0L) / 60_000L
    }

    internal fun snapshot(context: Context): Map<String, Long> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .mapNotNull { (target, value) -> (value as? Long)?.let { target to it.coerceAtLeast(0L) / 60_000L } }
            .toMap()

    private fun cancelLocked() {
        generation++
        job?.cancel()
        job = null
    }

    @JvmStatic fun stop() = synchronized(lock) {
        stoppedAt = maxOf(stoppedAt, System.currentTimeMillis())
        cancelLocked()
    }

    internal fun stopLaunch(launchedAt: Long) = synchronized(lock) {
        if (newestLaunch == launchedAt) {
            stoppedAt = maxOf(stoppedAt, System.currentTimeMillis())
            cancelLocked()
        }
    }

    @JvmStatic fun afterLaunch(context: Context, target: String, launchedAt: Long) {
        val app = context.applicationContext
        if (target.isBlank() || target == app.packageName) return
        synchronized(lock) {
            // Delayed settlement from a previous attempt cannot revive tracking
            // after the user returned or a newer launch took ownership.
            if (launchedAt <= maxOf(newestLaunch, stoppedAt) ||
                launchedAt > System.currentTimeMillis()) return
            newestLaunch = launchedAt
            cancelLocked()
            val own = generation
            val revision = GameSpaceSession.revision()
            job = scope.launch {
                try { track(app, target, launchedAt, own, revision) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) {
                    AppLogStore.warn("playtime", "Sessão de tempo encerrada: ${failure.javaClass.simpleName}")
                } finally {
                    synchronized(lock) { if (generation == own) job = null }
                }
            }
        }
    }

    private fun canObserve(app: Context, revision: Long): Boolean =
        GameSpaceSession.revision() == revision && GameSpaceSession.confirmed() &&
            PlaytimeCollector.hasUsageAccess(app) &&
            app.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false

    private suspend fun track(app: Context, target: String, launchedAt: Long, own: Long, revision: Long) {
        val service = app.getSystemService(UsageStatsManager::class.java) ?: return
        val begin = SystemClock.elapsedRealtime()
        var wall = System.currentTimeMillis()
        if (launchedAt <= 0 || wall < launchedAt || wall - launchedAt > LAUNCH_WAIT_MS) return
        // A successful Intent alone is not proof the user reached the game.
        var state: ForegroundSpan? = null
        while (SystemClock.elapsedRealtime() - begin <= LAUNCH_WAIT_MS) {
            if (!canObserve(app, revision)) return
            wall = System.currentTimeMillis()
            if (wall < launchedAt) return
            val events = service.queryEvents(launchedAt, wall + 1) ?: return
            val event = UsageEvents.Event()
            val observed = ForegroundSpan()
            while (events.hasNextEvent()) {
                if (!events.getNextEvent(event)) return
                applyEvent(observed, event, target)
                if (observed.left()) return
            }
            if (observed.active()) {
                state = observed
                break
            }
            // If the game was entered and then left, a new manual launch is
            // required; do not begin counting later unrelated use.
            if (observed.seen()) return
            delay(500L)
        }
        val foreground = state ?: return
        var elapsed = SystemClock.elapsedRealtime()
        // Start from observed foreground, not from Intent dispatch or old usage.
        while (true) {
            delay(ScopedPlaytimePolicy.POLL_MS)
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowWall = System.currentTimeMillis()
            val spanMs = nowElapsed - elapsed
            if (!canObserve(app, revision) ||
                !ScopedPlaytimePolicy.validInterval(spanMs, nowWall - wall)) return
            val events = service.queryEvents(wall + 1, nowWall + 1) ?: return
            val event = UsageEvents.Event()
            var cursor = 0L
            var amount = 0L
            while (events.hasNextEvent()) {
                if (!events.getNextEvent(event)) return
                val offset = ScopedPlaytimePolicy.credit(spanMs, nowWall - wall,
                    (event.timeStamp - wall).coerceAtLeast(0L)).coerceAtLeast(cursor)
                if (foreground.active()) amount += offset - cursor
                applyEvent(foreground, event, target)
                cursor = offset
                if (foreground.left()) break
            }
            if (foreground.active()) amount += spanMs - cursor
            if (amount > 0 && !persist(app, target, own, revision, amount)) return
            if (!foreground.active()) return
            elapsed = nowElapsed
            wall = nowWall
        }
    }

    @Suppress("DEPRECATION")
    private fun applyEvent(state: ForegroundSpan, event: UsageEvents.Event, target: String) {
        // No unrelated app name is persisted or exposed. A different foreground
        // application simply ends the eligible session.
        when {
            event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && event.packageName == target ->
                state.targetResumed(event.className)
            event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND && event.packageName == target ->
                state.targetPaused(event.className)
            event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND -> state.otherResumed()
        }
    }

    private fun persist(app: Context, target: String, own: Long, revision: Long, amount: Long): Boolean =
        synchronized(lock) {
            if (generation != own || !canObserve(app, revision)) return@synchronized false
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val total = prefs.getLong(target, 0L).coerceAtLeast(0L)
            prefs.edit().putLong(target, total + minOf(amount, Long.MAX_VALUE - total)).commit()
        }
}

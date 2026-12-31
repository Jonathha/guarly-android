package com.example.cloud

/** Scheduling policy independent from transport. No periodic network call at local-integrity cadence. */
internal object CloudLiveTiming {
    const val HEALTHY_CATCHUP_MS = 300_000L
    const val FALLBACK_SIGNAL_MS = 60_000L
    const val EVENT_DEBOUNCE_MS = 1_000L
    const val SESSION_FALLBACK_MS = 5 * 60_000L

    fun negotiatedSignalDue(now: Long,lastSignal: Long,healthy: Boolean,pending: Boolean,
                            jobRunning: Boolean,retryAt: Long,foreground: Boolean): Boolean {
        if (!foreground || jobRunning || now < retryAt) return false
        return if (healthy) pending && now-lastSignal >= EVENT_DEBOUNCE_MS
            else now-lastSignal >= SESSION_FALLBACK_MS
    }

    fun signalDue(now: Long, lastSignal: Long, healthy: Boolean, pending: Boolean,
                  jobRunning: Boolean, expired: Boolean, retryPending: Boolean, retryAt: Long): Boolean {
        if (jobRunning || now < retryAt) return false
        return expired || retryPending || (pending && now-lastSignal >= EVENT_DEBOUNCE_MS) ||
            now-lastSignal >= if (healthy) HEALTHY_CATCHUP_MS else FALLBACK_SIGNAL_MS
    }

    fun retryDelay(attempt: Int): Long = when (attempt) { 1 -> 10_000L; 2 -> 30_000L; else -> 60_000L }
    fun pendingDelay(now: Long, lastSignal: Long, pending: Boolean, jobRunning: Boolean, retryAt: Long): Long =
        if (!pending || jobRunning) FALLBACK_SIGNAL_MS else
            maxOf(EVENT_DEBOUNCE_MS - (now-lastSignal),retryAt-now,1L).coerceAtMost(FALLBACK_SIGNAL_MS)
}

/** During a continuously failed live connection, signal and reconnect attempts
 * share a single five-minute slot. Opening/actual head changes are separate. */
internal class NegotiatedBackupBudget(now: Long) {
    enum class Action { SIGNAL, RECONNECT }
    private var last = now
    private var next = Action.SIGNAL
    fun due(now: Long, healthy: Boolean, foreground: Boolean): Action? =
        next.takeIf { foreground && !healthy && now-last >= CloudLiveTiming.SESSION_FALLBACK_MS }
    fun nextAction(): Action = next
    fun delayUntilSlot(now: Long): Long = (CloudLiveTiming.SESSION_FALLBACK_MS-(now-last)).coerceAtLeast(1L)
    fun record(now: Long, action: Action) {
        if (action != next || now-last < CloudLiveTiming.SESSION_FALLBACK_MS) return
        last=now
        next=if(action==Action.SIGNAL)Action.RECONNECT else Action.SIGNAL
    }
}

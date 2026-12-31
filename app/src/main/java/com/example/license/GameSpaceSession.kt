package com.example.license

import java.util.concurrent.atomic.AtomicReference
import java.util.function.BooleanSupplier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-local bridge to the non-exported activity. Only LicenseGate publishes a confirmed grant. */
internal object GameSpaceSession {
    private val current = AtomicReference<LicenseClient.GrantDeadline?>()

    @JvmField @Volatile var onGrantChanged: Runnable? = null

    internal data class Invalidation(val revision: Long, val message: String, val commercialCheck: Boolean = false)
    private val revoked = MutableStateFlow(Invalidation(0L, ""))
    internal val invalidation = revoked.asStateFlow()
    internal fun revision(): Long = revoked.value.revision
    // Independent of the existing overlay callback. Activities observe changes
    // to this process grant only while visible, never the KEY or network.
    private val changes = MutableStateFlow(0L)
    // A successful settlement can request a single check after the user returns.
    private val deferredCheck = MutableStateFlow(false)
    internal val commercialCheckOnReturn = deferredCheck.asStateFlow()
    @Volatile private var gameOpenedRevision: Long? = null
    private var gameOpenedTarget: String? = null
    @Volatile private var continuationOnly = false

    @Synchronized internal fun noteGameOpened(expectedRevision: Long, target: String) {
        if (revision() == expectedRevision && target.isNotBlank() && !ProcessForegroundEntries.isForeground() &&
            current.get()?.remainingMs()?.let { it > 0L } == true) {
            gameOpenedRevision = expectedRevision
            gameOpenedTarget = target
        }
    }

    /** Existing overlay's frame sampler may continue only for the game actually
     * opened, never for a new target or beyond the previous signed interval. */
    @JvmStatic @Synchronized fun continuationAccessForGame(expectedRevision: Long, target: String?): Boolean =
        continuationOnly && !ProcessForegroundEntries.isForeground() &&
            target != null && target == gameOpenedTarget &&
            gameOpenedRevision == expectedRevision && revision() == expectedRevision && confirmed()


    @Synchronized internal fun mayContinueOpenedGame(expectedRevision: Long): Boolean =
        gameOpenedRevision == expectedRevision && revision() == expectedRevision && confirmed()

    @Synchronized internal fun deferCommercialCheck(expectedRevision: Long) {
        if (revision() == expectedRevision && confirmed()) {
            deferredCheck.value = true
            // A resumed protected Activity must return to the normal gate.
            if (ProcessForegroundEntries.isForeground()) notifyGrantChanged()
        }
    }

    /** Retain only the exact, previously signed interval of an already-open game.
     * No new protected Activity or launch is admitted while the UI is suspended. */
    @Synchronized internal fun retainOpenedGame(deadline: LicenseClient.GrantDeadline?, expectedRevision: Long): Boolean {
        if (!ownsCurrent(deadline, expectedRevision) || !mayContinueOpenedGame(expectedRevision)) return false
        continuationOnly = true
        notifyGrantChanged()
        return true
    }

    /** Typed cloud refusal can end cloud access while an already-open game
     * retains only its previous exact grant. Never derive a purchase verdict. */
    @Synchronized internal fun retainForCommercialRecheck(deadline: LicenseClient.GrantDeadline,
                                                           expectedRevision: Long): Boolean {
        if (ProcessForegroundEntries.isForeground() || !retainOpenedGame(deadline, expectedRevision)) return false
        deferredCheck.value = true
        return true
    }

    @Synchronized internal fun onProcessForeground() {
        gameOpenedRevision = null
        gameOpenedTarget = null
        if (continuationOnly && !deferredCheck.value) {
            continuationOnly = false
            current.set(null)
            notifyGrantChanged()
        } else if (deferredCheck.value) {
            // Preserve the KEY. Revision CAS prevents a response captured
            // before the return from publishing an old authorization.
            if (current.get() != null)
                invalidate(revision(), "Confirme novamente seu acesso.", commercialCheck = true)
            else deferredCheck.value = false
        }
    }


    private fun notifyGrantChanged() {
        changes.value += 1L
        onGrantChanged?.run()
    }

    /** Closes an already-open feature when its exact published session expires
     * or is cleared. A renewal cancels the old expiry waiter. Activity resume
     * guards still handle re-entry before a visible collector can run. The
     * callback returns true only when the feature has ended; a recovered grant
     * that won the race before the callback may instead leave it open. */
    @JvmStatic fun activityRevision(): Long = revision()

    @JvmStatic @Synchronized fun activityAccess(expectedRevision: Long): Boolean =
        revision() == expectedRevision && !continuationOnly &&
            !(deferredCheck.value && ProcessForegroundEntries.isForeground()) && confirmed()

    @JvmStatic fun watchActivityAccess(owner: LifecycleOwner, expectedRevision: Long, onUnavailable: BooleanSupplier) {
        owner.lifecycleScope.launch {
            var ended = false
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                changes.collectLatest {
                    while (!ended) {
                        val remaining = remainingMs()
                        if (!activityAccess(expectedRevision)) {
                            // An already-terminated feature must not be closed
                            // again when a new grant is published before its
                            // Activity has finished leaving STARTED.
                            ended = onUnavailable.asBoolean
                            continue
                        }
                        // A concurrent renewal may have won after the old
                        // remaining-time read; stay on the new grant.
                        if (remaining <= 0L) continue
                        // Re-read both elapsed and wall time (which can change
                        // independently) without making another server request.
                        delay(minOf(remaining, 30_000L))
                    }
                }
            }
        }
    }

    // A rejection observed by a protected request also tears down the live overlay.
    // Once this revision changes, a result captured before it cannot publish a grant.
    @Synchronized
    internal fun invalidate(expectedRevision: Long, message: String, commercialCheck: Boolean = false): Boolean {
        if (revision() != expectedRevision) return false
        current.set(null)
        continuationOnly = false
        gameOpenedRevision = null
        gameOpenedTarget = null
        deferredCheck.value = false
        revoked.value = Invalidation(expectedRevision + 1L, message, commercialCheck)
        notifyGrantChanged()
        return true
    }

    @Synchronized
    internal fun publish(deadline: LicenseClient.GrantDeadline, expectedRevision: Long): Boolean {
        if (revision() != expectedRevision || deadline.provisional) return false
        set(deadline)
        return true
    }

    @Synchronized
    fun set(deadline: LicenseClient.GrantDeadline?) {
        require(deadline?.provisional != true) { "Provisional session cannot authorize protected features" }
        current.set(deadline)
        continuationOnly = false
        if (deadline == null) {
            gameOpenedRevision = null
            gameOpenedTarget = null
            deferredCheck.value = false
        }
        notifyGrantChanged()
    }

    @Synchronized
    fun clear(deadline: LicenseClient.GrantDeadline?): Boolean {
        if (!current.compareAndSet(deadline, null)) return false
        continuationOnly = false
        gameOpenedRevision = null
        gameOpenedTarget = null
        deferredCheck.value = false
        notifyGrantChanged()
        return true
    }

    /** Existing authority is a specific published in-process object, never a
     * deadline reconstructed from disk or a stale Activity's reference. */
    @Synchronized internal fun ownsCurrent(deadline: LicenseClient.GrantDeadline?, expectedRevision: Long): Boolean =
        deadline != null && revision() == expectedRevision && current.get() === deadline && deadline.remainingMs() > 0L

    @JvmStatic fun remainingMs(): Long = current.get()?.remainingMs() ?: 0L
    @JvmStatic fun confirmed(): Boolean = remainingMs() > 0L
}

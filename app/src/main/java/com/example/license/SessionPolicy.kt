package com.example.license

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only a current signed grant and successful server checks permit access. */
internal object SessionPolicy {
    fun allowStart(remainingMs: Long, policyPassed: Boolean, confirmed: Boolean) =
        policyPassed && confirmed && remainingMs > 0

    // Cold entry still waits for fresh authorization. An already-published
    // process grant can survive a pending/transient check only until its own
    // original signed deadline, under the last successful update policy.
    fun allowInteraction(remainingMs: Long, policyPassed: Boolean, confirmed: Boolean, entryPending: Boolean) =
        !entryPending && allowStart(remainingMs, policyPassed, confirmed)

    fun allowRetainedInteraction(publishedRemainingMs: Long, ownsPublished: Boolean,
                                 lastPolicyAllowed: Boolean, definitiveBlocked: Boolean) =
        ownsPublished && lastPolicyAllowed && !definitiveBlocked && publishedRemainingMs > 0L

    // Existing overlays keep their exact signed interval through unknown
    // update-policy errors; UI interaction may still be blocked by the policy.
    fun keepPublishedOverlay(ownsPublished: Boolean, authorized: Boolean,
                             explicitPolicyBlock: Boolean, hardSessionError: Boolean) =
        ownsPublished && authorized && !explicitPolicyBlock && !hardSessionError

    data class EntryCheck(val entry: Long, val checked: Long, val policyReady: Boolean,
                          val canCheck: Boolean, val awaitingPolicy: Boolean) {
        val due get() = canCheck && (entry != checked || (policyReady && awaitingPolicy))
    }

    suspend fun <T> revalidate(request: () -> T): T = withContext(Dispatchers.IO) { request() }

    // A proof fetched earlier in the same entry is not a permanent cached
    // authorization and cannot be carried across process/foreground changes.
    fun freshSigningProof(completedAt: Long, now: Long): Boolean =
        completedAt >= 0 && now >= completedAt && now - completedAt <= 5_000L

    fun temporary(status: Int) = status == 408 || status == 425 || status == 429 || status >= 500

    fun keyDenied(status: Int, valid: Any?, code: String) =
        status == 403 && valid == false && code == "KEY_DENIED"

    // Only a typed, authenticated Worker verdict is definitive. A generic 403
    // (challenge/proof failed) or an incompatible response must not be called an invalid KEY.
    fun sessionDenied(status: Int, valid: Any?, code: String) =
        status == 403 && valid == false && (code == "KEY_DENIED" || code == "SESSION_DENIED")

    // Unlike a generic error from a separate protected operation, this is the
    // server's actual verified-session endpoint. A formal refusal still closes
    // the session, but never labels the KEY invalid without a typed verdict.
    fun verifySessionRefused(status: Int, valid: Any?) = status == 403 && valid == false

    fun protectedDenied(status: Int, success: Any?, code: String) =
        sessionDenied(status, success, code)
}

/** Process foreground starts increment only after a real process stop. The
 * initial start is entry zero; activity changes/pauses are not inputs. */
internal class ForegroundEntryTracker {
    var entry: Long = 0
        private set
    private var started = false
    private var stopped = false

    fun onStart(): Long {
        if (started && stopped) entry++
        started = true
        stopped = false
        return entry
    }

    fun onStop() {
        if (started) stopped = true
    }
}


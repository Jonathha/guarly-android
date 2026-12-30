package com.example.license

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SessionPolicyTest {
    @org.junit.Test fun preflightProofIsBoundedAndRejectsClockRollback() {
        org.junit.Assert.assertTrue(SessionPolicy.freshSigningProof(1000, 1000))
        org.junit.Assert.assertTrue(SessionPolicy.freshSigningProof(1000, 6000))
        org.junit.Assert.assertFalse(SessionPolicy.freshSigningProof(1000, 6001))
        org.junit.Assert.assertFalse(SessionPolicy.freshSigningProof(1000, 999))
        org.junit.Assert.assertFalse(SessionPolicy.freshSigningProof(-1, 1000))
    }

    @Test fun slowServerKeepsForegroundBlockedUntilRemoteConfirmation() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val ui = Thread.currentThread()
        val remote = async {
            SessionPolicy.revalidate {
                started.complete(Unit)
                assertNotSame(ui, Thread.currentThread())
                release.await(3, TimeUnit.SECONDS)
            }
        }
        started.await()
        try {
            assertFalse(remote.isCompleted)
            assertFalse(SessionPolicy.allowInteraction(1000, true, true, entryPending = true))
            assertFalse(SessionPolicy.allowInteraction(1000, true, false, entryPending = false))
            assertFalse(SessionPolicy.allowInteraction(0, true, true, entryPending = false))
            assertFalse(SessionPolicy.allowStart(1000, true, false))
        } finally {
            release.countDown()
        }
        val confirmed = remote.await()
        assertTrue(SessionPolicy.allowStart(1000, true, confirmed))
        assertTrue(SessionPolicy.allowInteraction(1000, true, confirmed, entryPending = false))
        assertFalse(SessionPolicy.allowInteraction(1000, false, confirmed, entryPending = false))
        assertFalse(SessionPolicy.allowStart(0, true, true))
        assertFalse(SessionPolicy.allowStart(1000, false, true))
    }

    @Test fun existingPublishedGrantSurvivesOnlyPendingOrTemporaryPolicy() {
        // No cold/cached/disk deadline is enough: actual process ownership is required.
        assertFalse(SessionPolicy.allowRetainedInteraction(1000,false,true,false))
        assertFalse(SessionPolicy.allowRetainedInteraction(1000,true,false,false))
        assertTrue(SessionPolicy.allowRetainedInteraction(1000,true,true,false))
        // Expiry and explicit denial/required update cannot retain the old interval.
        assertFalse(SessionPolicy.allowRetainedInteraction(0,true,true,false))
        assertFalse(SessionPolicy.allowRetainedInteraction(1000,true,true,true))
        // A longer pending grant cannot substitute for the expired published one.
        assertFalse(SessionPolicy.allowInteraction(60_000,false,true,true))
        assertFalse(SessionPolicy.allowRetainedInteraction(-1,true,true,false))
        assertTrue(SessionPolicy.allowInteraction(60_000,true,true,false))
    }

    @Test fun foregroundRetryStateChangesEvenWhenDueStaysTrue() {
        val pending=SessionPolicy.EntryCheck(3,2,false,true,false)
        val recovered=SessionPolicy.EntryCheck(3,3,true,true,true)
        assertTrue(pending.due)
        assertTrue(recovered.due)
        assertNotEquals(pending,recovered) // snapshotFlow cannot conflate equal booleans
        // The ready retry consumes the awaiting flag before validating again.
        assertFalse(recovered.copy(awaitingPolicy=false).due)
        assertFalse(pending.copy(checked=3,awaitingPolicy=true).due)
        assertFalse(pending.copy(canCheck=false).due)
    }

    @Test fun unknownPolicyErrorBlocksNewUiButPreservesOnlyExistingOverlayGrant() {
        assertFalse(SessionPolicy.allowRetainedInteraction(1000,true,false,false))
        assertTrue(SessionPolicy.keepPublishedOverlay(true,true,false,false))
        assertFalse(SessionPolicy.keepPublishedOverlay(false,true,false,false)) // expired/revoked/not owned
        assertFalse(SessionPolicy.keepPublishedOverlay(true,true,true,false)) // mandatory update
        assertFalse(SessionPolicy.keepPublishedOverlay(true,false,false,false)) // definitive KEY/local integrity
        assertFalse(SessionPolicy.keepPublishedOverlay(true,true,false,true))
    }

    @Test fun updatePolicyOnlyRecognizesTransportFailuresAsTemporary() {
        assertTrue(RequiredUpdate.temporaryFailure(UpdatePolicyTransportFailure(java.net.SocketTimeoutException())))
        for (status in listOf(408,425,429,500,503)) assertTrue(RequiredUpdate.temporaryFailure(UpdatePolicyHttpFailure(status)))
        for (status in listOf(400,403,404)) assertFalse(RequiredUpdate.temporaryFailure(UpdatePolicyHttpFailure(status)))
        assertFalse(RequiredUpdate.temporaryFailure(java.io.IOException("local APK file failure")))
        assertFalse(RequiredUpdate.temporaryFailure(javax.net.ssl.SSLHandshakeException("certificate rejected")))
        assertFalse(RequiredUpdate.temporaryFailure(org.json.JSONException("unknown response")))
        assertFalse(RequiredUpdate.temporaryFailure(UpdateUnavailable()))
    }

    @Test fun networkAndSecurityErrorsAreNotKeyVerdicts() {
        for (status in listOf(408, 425, 429, 500, 503)) {
            assertTrue(SessionPolicy.temporary(status))
            assertFalse(SessionPolicy.keyDenied(status, false, "KEY_DENIED"))
        }
        assertFalse(SessionPolicy.keyDenied(403, false, ""))
        assertFalse(SessionPolicy.keyDenied(403, null, "KEY_DENIED"))
        assertTrue(SessionPolicy.keyDenied(403, false, "KEY_DENIED"))
    }

    @Test fun foregroundTrackerRequiresAnActualProcessStop() {
        val tracker = ForegroundEntryTracker()
        tracker.onStop() // no entry had started yet
        assertEquals(0L, tracker.onStart())
        repeat(10) {
            // Activity navigation, pause/resume and duplicate starts are not
            // process-stop transitions.
            assertEquals(0L, tracker.onStart())
        }
        tracker.onStop()
        tracker.onStop()
        assertEquals(1L, tracker.onStart())
        assertEquals(1L, tracker.onStart())
        tracker.onStop()
        assertEquals(2L, tracker.onStart())
    }

    @Test fun onlyTypedWorkerDenialsInvalidateTheSession() {
        val definitive = listOf("KEY_DENIED", "SESSION_DENIED")
        definitive.forEach { code ->
            assertTrue(SessionPolicy.sessionDenied(403, false, code))
            assertTrue(SessionPolicy.protectedDenied(403, false, code))
            assertFalse(SessionPolicy.sessionDenied(403, true, code))
            assertFalse(SessionPolicy.sessionDenied(403, null, code))
            for (status in listOf(200, 400, 402, 409, 429, 500, 503)) {
                assertFalse(SessionPolicy.protectedDenied(status, false, code))
            }
        }
        for (code in listOf("", "CHALLENGE_INVALID", "INSUFFICIENT_CREDITS", "APK_VERSION_NOT_LISTED")) {
            assertFalse(SessionPolicy.sessionDenied(403, false, code))
            assertFalse(SessionPolicy.protectedDenied(403, false, code))
        }
        assertFalse(SessionPolicy.keyDenied(403, false, "SESSION_DENIED"))
        assertTrue(SessionPolicy.verifySessionRefused(403, false))
        assertFalse(SessionPolicy.verifySessionRefused(403, null))
        assertFalse(SessionPolicy.verifySessionRefused(403, true))
        assertFalse(SessionPolicy.verifySessionRefused(503, false))
    }

    @Test fun walletResponsesRequireRealBalancesAndConfirmedCost() {
        val json = JSONObject().put("success", true).put("accountId", 23).put("balance", 400)
        assertEquals(400, CreditsClient.parseServerResponse(200, json, false).balance)
        json.put("balance", 380).put("cost", 20).put("chargedCost", 20).put("replayed", false)
        assertFalse(CreditsClient.parseGameSpaceResponse(200, json).ok)
        json.put("phase", "prepare")
        assertFalse(CreditsClient.parseGameSpaceResponse(200, json).ok)
        json.put("phase", "dispatch")
        assertEquals(20, CreditsClient.parseGameSpaceResponse(200, json).chargedCost)
        json.put("replayed", true)
        assertFalse(CreditsClient.parseGameSpaceResponse(200, json).ok)
        json.put("chargedCost", 0)
        val retry = CreditsClient.parseGameSpaceResponse(200, json)
        assertEquals(0, retry.chargedCost)
        assertEquals(380, retry.balance)
        json.put("success", false).put("balance", 7).put("code", "INSUFFICIENT_CREDITS")
        assertTrue(CreditsClient.parseGameSpaceResponse(402, json).insufficientCredits)
        assertFalse(CreditsClient.parseServerResponse(503, json, false).insufficientCredits)
        json.remove("balance")
        assertFalse(CreditsClient.parseGameSpaceResponse(402, json).insufficientCredits)
    }

    @Test fun gameSpacePlanAndWalletAreIndependent() {
        val json = JSONObject().put("success", true).put("accountId", 23).put("balance", 0)
            .put("phase", "dispatch").put("cost", 0).put("chargedCost", 0).put("replayed", false)
        fun parse() = CreditsClient.parseGameSpaceResponse(200, json)
        assertFalse(parse().ok)
        json.put("accessPlan", "free")
        assertFalse(parse().ok)
        json.put("accessPlan", "plus")
        assertFalse(parse().ok)
        json.put("planEndsAt", System.currentTimeMillis() + 60000)
        assertTrue(parse().ok)
        assertEquals(0, parse().startCost)
        assertEquals(0, parse().balance)
        assertTrue(parse().activePlan!!.customizable)
        json.put("cost", 20).put("chargedCost", 20)
        assertFalse(parse().ok)
        json.put("planEndsAt", System.currentTimeMillis() - 1)
        assertTrue(parse().ok)
        assertEquals(CreditsClient.Plan.CREDITS, parse().activePlan)
        assertEquals(20, parse().startCost)
        json.put("cost", 0).put("chargedCost", 0)
        assertTrue(parse().ok) // Settlement for a previously authorized start.
        json.put("accessPlan", "infinite").remove("planEndsAt")
        assertTrue(parse().unlimited)
        assertEquals(0, parse().chargedCost)
    }
}

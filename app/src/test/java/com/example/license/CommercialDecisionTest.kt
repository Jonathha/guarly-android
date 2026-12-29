package com.example.license

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CommercialDecisionTest {
    private val now = 100_000L
    private fun payload(status: Any?, deadline: Any? = JSONObject.NULL) =
        JSONObject().put("commercialAccess", status).put("commercialPlanEndsAt", deadline)
            .put("timestamp", now)

    @Test fun strictSignedContractDistinguishesEveryCommercialState() {
        assertEquals(CommercialAccess.ACTIVE, CommercialDecision.fromVerifiedPayload(payload("active"), now).access)
        assertEquals(CommercialAccess.ACTIVE, CommercialDecision.fromVerifiedPayload(payload("active", now + 500), now).access)
        assertEquals(CommercialAccess.TRIAL_EXHAUSTED, CommercialDecision.fromVerifiedPayload(payload("trial_exhausted"), now).access)
        assertEquals(CommercialDecision(CommercialAccess.PLAN_EXPIRED, now - 1),
            CommercialDecision.fromVerifiedPayload(payload("plan_expired", now - 1), now))
        assertFalse(CommercialAccess.UNAVAILABLE.requiresPurchase)
        assertFalse(CommercialAccess.ACTIVE.requiresPurchase)
        assertTrue(CommercialAccess.PLAN_EXPIRED.requiresPurchase)
    }

    @Test fun malformedMissingOrStaleCommercialDeadlineNeverAuthorizesOrInventsPurchase() {
        for (bad in listOf(
            JSONObject(), payload(true), payload("ACTIVE"), payload("unknown"), payload("trial_partial"),
            payload("credits_insufficient"), payload("active", "100500"),
            payload("active", now), payload("active", now - 1), payload("active", 0), payload("active", 100_001.5),
            payload("plan_expired"), payload("plan_expired", now + 1), payload("trial_exhausted", now),
            payload("active").apply { remove("commercialPlanEndsAt") },
            payload("active").apply { remove("timestamp") },
            payload("plan_expired", now - 1).apply { remove("timestamp") },
            payload("plan_expired", now - 1).put("timestamp", 0),
            payload("plan_expired", now - 1).put("timestamp", now.toString()),
            payload("active").put("timestamp", 100_000.5)
        )) {
            assertEquals(CommercialAccess.UNAVAILABLE, CommercialDecision.fromVerifiedPayload(bad, now).access)
        }
    }

    @Test fun onlyConfirmedFreeZeroSettlementRequestsDeferredCommercialRefresh() {
        val trial = CreditsClient.Result(true, 0, 300, "0", "", accessPlan = CreditsClient.Plan.FREE)
        assertTrue(trial.exhaustedTrial)
        for (balance in listOf(null, 1, 7, 19, 20, 300)) assertFalse(trial.copy(balance = balance).exhaustedTrial)
        for (plan in CreditsClient.Plan.entries.filter { it != CreditsClient.Plan.FREE }) {
            assertFalse(trial.copy(accessPlan = plan).exhaustedTrial)
        }
        assertFalse(trial.copy(ok = false).exhaustedTrial)
        assertFalse(trial.copy(accessPlan = null).exhaustedTrial)
    }

    @Test fun onlyExactTypedCommercialErrorsRequestASeparateSignedRecheck() {
        assertTrue(CommercialDecision.needsFreshVerification(402, "COMMERCIAL_ACCESS_REQUIRED"))
        assertTrue(CommercialDecision.needsFreshVerification(503, "COMMERCIAL_ACCESS_UNAVAILABLE"))
        assertFalse(CommercialDecision.needsFreshVerification(402, "INSUFFICIENT_CREDITS"))
        assertFalse(CommercialDecision.needsFreshVerification(403, "KEY_DENIED"))
        assertFalse(CommercialDecision.needsFreshVerification(500, "COMMERCIAL_ACCESS_REQUIRED"))
        assertFalse(CommercialDecision.needsFreshVerification(200, "COMMERCIAL_ACCESS_REQUIRED"))
    }
}

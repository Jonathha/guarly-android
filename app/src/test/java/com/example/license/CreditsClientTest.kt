package com.example.license

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreditsClientTest {
    @Test
    fun clearedClosedDispatchAllowsFreshPrepareOnTheSameTapButAmbiguousFailureDoesNot() {
        val failed = CreditsClient.Result(false, null, null, "Indisponível", "Tentativa encerrada.")
        val closed = JSONObject().put("success", false).put("code", "ATTEMPT_CLOSED")
        val conflict = JSONObject().put("success", false).put("code", "REQUEST_CONFLICT")
        fun result(status: Int, json: JSONObject) = CreditsClient.GameSpaceAdmissionResult(
            failed, null, CreditsClient.isExpiredGameSpaceResponse("dispatch", status, json)
        )
        assertTrue(result(409, closed).canPrepareAfterReconcile())
        assertFalse(result(409, conflict).canPrepareAfterReconcile())
        assertFalse(result(503, closed).canPrepareAfterReconcile())
        assertFalse(result(402, JSONObject().put("code", "INSUFFICIENT_CREDITS")).canPrepareAfterReconcile())
        assertTrue(CreditsClient.GameSpaceAdmissionResult(failed.copy(ok = true), null).canPrepareAfterReconcile())
    }

    @Test
    fun formatDisplayBalanceUses99PlusOnlyAtOrAbove99() {
        assertEquals("99+", CreditsClient.formatDisplayBalance(150))
        assertEquals("99+", CreditsClient.formatDisplayBalance(99))
        assertEquals("98", CreditsClient.formatDisplayBalance(98))
        assertEquals("0", CreditsClient.formatDisplayBalance(0))
    }

    @Test
    fun parseServerResponseReadsRealBalanceAndInsufficientCredits() {
        val okJson = JSONObject()
            .put("success", true)
            .put("balance", 150)
            .put("maxBalance", 300)
            .put("displayBalance", "99+")
        val ok = CreditsClient.parseServerResponse(200, okJson, isConsume = false)
        assertTrue(ok.ok)
        assertEquals(150, ok.balance)
        assertEquals(300, ok.maxBalance)
        assertEquals("99+", ok.displayBalance)
        assertFalse(ok.insufficientCredits)

        val deniedJson = JSONObject()
            .put("success", false)
            .put("code", "INSUFFICIENT_CREDITS")
            .put("balance", 0)
            .put("maxBalance", 300)
            .put("displayBalance", "0")
            .put("message", "Créditos insuficientes.")
        val denied = CreditsClient.parseServerResponse(402, deniedJson, isConsume = true)
        assertFalse(denied.ok)
        assertTrue(denied.insufficientCredits)
        assertEquals(0, denied.balance)
        assertEquals("0", denied.displayBalance)
    }

    @Test
    fun fetchBalanceWithoutLicenseDoesNotFake99Plus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = CreditsClient.fetchBalance(context)
        assertFalse(result.ok)
        assertEquals("Sem licença", result.displayBalance)
    }

    private fun preparation(cost: Number = 20, charged: Number = 0) = JSONObject()
        .put("success", true)
        .put("phase", "prepare")
        .put("accountId", 123)
        .put("balance", 100)
        .put("displayBalance", "100")
        .put("cost", cost)
        .put("chargedCost", charged)
        .put("accessPlan", "CREDITS")

    @Test
    fun prepareCapturesCostWithoutDependingOnBoxedNumberType() {
        val result = CreditsClient.parseGameSpacePreparation(preparation(20L, 0L))
        assertTrue(result.result.ok)
        assertEquals(20, result.authorizedCost)
        assertEquals(0, result.result.chargedCost)
        assertEquals(null, result.issue)
    }

    @Test
    fun prepareRetainsZeroCostForUnlimitedPlan() {
        val result = CreditsClient.parseGameSpacePreparation(
            preparation(0, 0).put("accessPlan", "INFINITE").put("balance", 0)
        )
        assertTrue(result.result.ok)
        assertEquals(0, result.authorizedCost)
    }

    @Test
    fun prepareRejectsWrongPhaseDebitsCostAndMissingAccount() {
        val invalid = listOf(
            preparation().put("phase", "dispatch"),
            preparation(charged = 1),
            preparation(cost = 0),
            preparation(cost = 20.5),
            preparation().put("cost", "20"),
            preparation().put("balance", 19),
            preparation().apply { remove("accountId") }
        )
        for (json in invalid) {
            val result = CreditsClient.parseGameSpacePreparation(json)
            assertFalse(result.result.ok)
            assertEquals(null, result.authorizedCost)
            assertTrue(!result.issue.isNullOrBlank())
        }
    }

    @Test
    fun startAuthExpiredOnlyExpiresPreparePhase() {
        val expiredAuth = JSONObject().put("success", false).put("code", "START_AUTH_EXPIRED")
        val closed = JSONObject().put("success", false).put("code", "ATTEMPT_CLOSED")
        val conflict = JSONObject().put("success", false).put("code", "REQUEST_CONFLICT")

        assertTrue(CreditsClient.isExpiredGameSpaceResponse("prepare", 409, expiredAuth))
        assertFalse(CreditsClient.isExpiredGameSpaceResponse("dispatch", 409, expiredAuth))
        assertFalse(CreditsClient.isExpiredGameSpaceResponse("prepare", 503, expiredAuth))

        assertTrue(CreditsClient.isExpiredGameSpaceResponse("prepare", 409, closed))
        assertTrue(CreditsClient.isExpiredGameSpaceResponse("dispatch", 409, closed))
        assertFalse(CreditsClient.isExpiredGameSpaceResponse("prepare", 409, conflict))
    }

    @Test
    fun timedPrepareDoesNotDeriveSignedCostFromDeviceWallClock() {
        val expiredLocal = preparation(0, 0).put("accessPlan", "PLUS")
            .put("planEndsAt", System.currentTimeMillis() - 1).put("balance", 0)
        val activeLocal = preparation(20, 0).put("accessPlan", "PLUS")
            .put("planEndsAt", System.currentTimeMillis() + 60_000)
        // These responses can be legitimate at the Worker. Only a matching,
        // unexpired signed permit can turn either into an admission.
        assertEquals(0, CreditsClient.parseGameSpacePreparation(expiredLocal).authorizedCost)
        assertEquals(20, CreditsClient.parseGameSpacePreparation(activeLocal).authorizedCost)
        assertFalse(CreditsClient.parseGameSpacePreparation(expiredLocal.apply { remove("planEndsAt") }).result.ok)
        assertFalse(CreditsClient.parseGameSpacePreparation(preparation(20, 0).put("accessPlan", "INFINITE")).result.ok)
        assertFalse(CreditsClient.parseGameSpacePreparation(preparation(7, 0).put("accessPlan", "PLUS")
            .put("planEndsAt", System.currentTimeMillis() + 60_000)).result.ok)
    }

    @Test
    fun settlementRequiresOriginalSignedCostEvenWhenPlanChanges() {
        val response = preparation(20, 20).put("phase", "dispatch").put("replayed", false)
            .put("accessPlan", "PLUS").put("planEndsAt", System.currentTimeMillis() + 60_000)
        // Existing pendings without a stored cost retain their old behavior.
        assertFalse(CreditsClient.parseGameSpaceResponse(200, response).ok)
        assertTrue(CreditsClient.parseGameSpaceResponse(200, response, 20).ok)
        assertFalse(CreditsClient.parseGameSpaceResponse(200, response, 0).ok)
        response.put("chargedCost", 0).put("replayed", true)
        assertTrue(CreditsClient.parseGameSpaceResponse(200, response, 20).ok)
        response.put("cost", 0)
        assertFalse(CreditsClient.parseGameSpaceResponse(200, response, 20).ok)
        assertTrue(CreditsClient.parseGameSpaceResponse(200, response, 0).ok)
        assertFalse(CreditsClient.parseGameSpaceResponse(200, response, 1).ok)
    }

    @Test
    fun permitTimingDiagnosticsNeverExtendTheSignedWindow() {
        val issue = 100_000L
        val expires = issue + 120_000L
        fun check(now: Long, end: Long = expires, planDeadline: Long? = null) =
            GameSpaceStartPermit.timingRejection(issue, end, now, planDeadline)
        assertEquals(null, check(issue))
        assertEquals(null, check(expires - 1))
        assertEquals(GameSpaceStartPermit.Rejection.CLOCK, check(issue - 1))
        assertEquals(GameSpaceStartPermit.Rejection.EXPIRED, check(expires))
        assertEquals(GameSpaceStartPermit.Rejection.INVALID, check(issue, expires + 1))
        assertEquals(GameSpaceStartPermit.Rejection.INVALID, check(issue, issue))
        assertEquals(GameSpaceStartPermit.Rejection.INVALID, check(issue, planDeadline = expires - 1))
        assertEquals(null, check(issue, planDeadline = expires))
    }

    @Test
    fun reservedCreditsDoNotOpenPurchaseOrAskForAnotherKey() {
        val result = CreditsClient.parseGameSpaceResponse(409, JSONObject()
            .put("success", false).put("code", "CREDITS_RESERVED")
            .put("accountId", 123).put("balance", 20)
            .put("message", "Saldo reservado por uma autorização anterior."))
        assertFalse(result.ok)
        assertFalse(result.insufficientCredits)
        assertFalse(result.retryable)
        assertEquals("Saldo reservado por uma autorização anterior.", result.message)
    }
}

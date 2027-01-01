package com.example.ui.zayon

import com.example.license.CreditsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWalletAdapterTest {
    private val result = CreditsClient.Result(
        ok = true, balance = 15, maxBalance = 300, displayBalance = "15",
        message = "diagnóstico interno", accountId = "conta-sintetica",
        displayName = "Conta de teste", accessPlan = CreditsClient.Plan.PRO,
        planEndsAt = 86_400_000L
    )

    @Test fun visualSnapshotContainsOnlyFieldsUsedByTheOriginalPresentation() {
        assertEquals(HomeWalletView(true, 15, 300, false, true, 86_400_000L,
            true, "Conta de teste"), result.toHomeWalletView())
        assertEquals(result.toHomeWalletView(),
            result.copy(message = "outra mensagem", chargedCost = 20, replayed = true,
                retryable = true, fromCache = true, displayBalance = "outra",
                accountId = "outro-identificador").toHomeWalletView())
    }

    @Test fun preservesUnknownAccountAndPlanWithoutCreatingAuthorization() {
        assertNull((null as CreditsClient.Result?).toHomeWalletView())
        val plan = requireNotNull(result.copy(accessPlan = CreditsClient.Plan.INFINITE,
            accountId = null, ok = false).toHomeWalletView())
        assertTrue(plan.lifetimePlan)
        assertFalse(plan.ok)
        assertFalse(plan.hasAccount)
        assertFalse(plan.timed)
    }
}

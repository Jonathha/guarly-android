package com.example.ui.zayon

import com.example.license.CreditsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomePlanRefreshTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private fun wallet(plan: CreditsClient.Plan, remaining: Long?, ok: Boolean = true, balance: Int? = 0) =
        CreditsClient.Result(ok = ok, balance = balance, maxBalance = 1,
            displayBalance = balance?.toString() ?: "—", message = "", accountId = "account",
            accessPlan = plan, planEndsAt = remaining?.let { now + it })

    @Test fun everyTimedPlanSchedulesNextDayBoundaryAndExactExpiration() {
        listOf(CreditsClient.Plan.START, CreditsClient.Plan.PLUS, CreditsClient.Plan.PRO,
            CreditsClient.Plan.ULTRA).forEach { plan ->
            assertEquals(day, homePlanNextRefresh(wallet(plan, 30 * day), now))
            assertEquals(1L, homePlanNextRefresh(wallet(plan, 20 * day + 1), now))
            assertEquals(42L, homePlanNextRefresh(wallet(plan, 42), now))
            assertNull(homePlanNextRefresh(wallet(plan, 0), now))
            assertNull(homePlanNextRefresh(wallet(plan, -1), now))
        }
    }

    @Test fun unknownFailedAndNonTimedPlansNeverSchedule() {
        assertNull(homePlanNextRefresh(null, now))
        assertNull(homePlanNextRefresh(wallet(CreditsClient.Plan.ULTRA, null), now))
        assertNull(homePlanNextRefresh(wallet(CreditsClient.Plan.ULTRA, day, balance = null), now))
        assertNull(homePlanNextRefresh(wallet(CreditsClient.Plan.ULTRA, day, ok = false), now))
        listOf(CreditsClient.Plan.INFINITE, CreditsClient.Plan.CREDITS, CreditsClient.Plan.FREE).forEach {
            assertNull(homePlanNextRefresh(wallet(it, day), now))
        }
    }

    @Test fun delayIsPositiveAndNeverExtendsPastDisplayedDayOrBenefit() {
        val random = Random(173)
        repeat(1000) {
            val remaining = random.nextLong(1, 32 * day)
            val refresh = requireNotNull(homePlanNextRefresh(wallet(CreditsClient.Plan.ULTRA, remaining), now))
            val countBefore = (remaining - 1) / day + 1
            val countAtRefresh = if (remaining == refresh) 0L else (remaining - refresh - 1) / day + 1
            assertTrue(refresh in 1..minOf(day, remaining))
            assertEquals(countBefore - 1, countAtRefresh)
        }
    }
}

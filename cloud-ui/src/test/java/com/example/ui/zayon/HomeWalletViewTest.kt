package com.example.ui.zayon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeWalletViewTest {
    private val now = 1_000_000L
    private val day = 86_400_000L

    private fun view(remaining: Long) = HomeWalletView(
        ok = true, balance = 25, maxBalance = 300, lifetimePlan = false,
        timed = true, planEndsAt = now + remaining, hasAccount = true, displayName = "Conta"
    )

    @Test fun confirmedTimedPlanKeepsItsOriginalDayBoundary() {
        assertEquals(day, nextHomePlanRefresh(view(day), now))
        assertEquals(1L, nextHomePlanRefresh(view(day + 1), now))
        assertEquals(42L, nextHomePlanRefresh(view(42L), now))
        assertEquals(day, nextHomePlanRefresh(view(3 * day), now))
        assertNull(nextHomePlanRefresh(view(0L), now))
        assertNull(nextHomePlanRefresh(view(-1L), now))
    }

    @Test fun absentOrUnconfirmedWalletDoesNotCreateTimedBenefit() {
        assertNull(nextHomePlanRefresh(null, now))
        assertNull(nextHomePlanRefresh(view(day).copy(ok = false), now))
        assertNull(nextHomePlanRefresh(view(day).copy(balance = null), now))
        assertNull(nextHomePlanRefresh(view(day).copy(timed = false), now))
        assertNull(nextHomePlanRefresh(view(day).copy(planEndsAt = null), now))
    }
}

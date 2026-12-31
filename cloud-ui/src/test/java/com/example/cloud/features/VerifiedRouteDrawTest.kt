package com.example.cloud.features

import com.example.cloud.ui.ProvisionalHomeRoute
import com.example.ui.navigation.AppScreen
import org.junit.Assert.*
import org.junit.Test

class VerifiedRouteDrawTest {
    @Test fun onlySafeRouteIdsCanBeReturnedToTheShell() {
        val mapped = AppScreen.entries.mapNotNull { it.toProvisionalRouteOrNull() }
        assertEquals(ProvisionalHomeRoute.entries.toSet(), mapped.toSet())
        assertEquals(ProvisionalHomeRoute.entries.size, mapped.size)
        for (route in ProvisionalHomeRoute.entries) assertEquals(route, route.toAppScreen().toProvisionalRouteOrNull())
        for (protected in listOf(AppScreen.FREE_FIRE, AppScreen.TWEAKS, AppScreen.HISTORY,
            AppScreen.HELP, AppScreen.LOGS_APPS, AppScreen.LOGS_PING))
            assertNull(protected.toProvisionalRouteOrNull())
    }

    @Test fun onlyTheActuallyVisibleSelectedRouteMayReportPresentation() {
        for (route in ProvisionalHomeRoute.entries) {
            val selected = route.toAppScreen()
            assertEquals(route.name, selected.name)
            assertTrue(actualRouteDrawEligible(route, selected, true, true, true, 120, 240, true))
            assertFalse(actualRouteDrawEligible(route, selected, true, false, true, 120, 240, true))
            assertFalse(actualRouteDrawEligible(route, selected, true, true, false, 120, 240, true))
            assertFalse(actualRouteDrawEligible(route, selected, true, true, true, 0, 240, true))
            assertFalse(actualRouteDrawEligible(route, selected, true, true, true, 120, 0, true))
            assertFalse(actualRouteDrawEligible(route, selected, true, true, true, 120, 240, false))
            for (other in AppScreen.entries.filter { it != selected }) {
                assertFalse(actualRouteDrawEligible(route, other, true, true, true, 120, 240, true))
            }
            if (route != ProvisionalHomeRoute.HOME)
                assertFalse(actualRouteDrawEligible(route, selected, false, true, true, 120, 240, true))
        }
    }
}

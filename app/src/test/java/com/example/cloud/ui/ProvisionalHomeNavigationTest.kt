package com.example.cloud.ui

import android.app.Activity
import android.view.View
import org.junit.Assert.*
import org.junit.Test

class ProvisionalHomeNavigationTest {
    private class Entry : CloudUiEntry, CloudUiNavigation {
        val routes = mutableListOf<ProvisionalHomeRoute>()
        override fun setInitialRoute(route: ProvisionalHomeRoute) { routes += route }
        override fun observeRoute(observer: (ProvisionalHomeRoute) -> Unit) = Unit
        override fun createView(host: Activity, callback: CloudUiReadyCallback): View = error("Must not create product UI")
        override fun update(remoteConfirmed: Boolean) = Unit
        override fun dispose() = Unit
    }

    @Test fun firstActivationFailedAuthorizationAndExpiryNeverShowPublicHome() {
        assertTrue(ProvisionalHomeNavigation.eligible(true, true, true, true, 1000, true))
        assertFalse(ProvisionalHomeNavigation.eligible(false, true, true, true, 1000, true))
        assertFalse(ProvisionalHomeNavigation.eligible(true, false, true, true, 1000, true))
        assertFalse(ProvisionalHomeNavigation.eligible(true, true, false, true, 1000, true))
        assertFalse(ProvisionalHomeNavigation.eligible(true, true, true, false, 1000, true))
        assertFalse(ProvisionalHomeNavigation.eligible(true, true, true, true, 0, true))
        assertFalse(ProvisionalHomeNavigation.eligible(true, true, true, true, 1000, false))
    }

    @Test fun everyCardIsLockedExceptThePublicSettingsRoute() {
        assertEquals(ProvisionalHomeRoute.entries.toSet(), ProvisionalHomeNavigation.pages.keys)
        assertEquals(setOf(ProvisionalHomeRoute.HOME, ProvisionalHomeRoute.PROFILE, ProvisionalHomeRoute.GAME_LAB),
            ProvisionalHomeNavigation.tabs.toSet())
        for ((route, cards) in ProvisionalHomeNavigation.pages) {
            for (card in cards) {
                val target = ProvisionalHomeNavigation.targetForCard(route, card.id)
                if (route == ProvisionalHomeRoute.PROFILE && card.id == "settings")
                    assertEquals(ProvisionalHomeRoute.SETTINGS, target)
                else {
                    assertNull("Action exposed on ${route.name}/${card.id}", target)
                    assertTrue(card.lockedDescription.isNotBlank())
                }
            }
            assertNull(ProvisionalHomeNavigation.targetForCard(route, "unknown"))
        }
        assertEquals(ProvisionalHomeRoute.PROFILE, ProvisionalHomeNavigation.back(ProvisionalHomeRoute.SETTINGS))
        assertEquals(ProvisionalHomeRoute.HOME, ProvisionalHomeNavigation.back(ProvisionalHomeRoute.GAME_LAB))
    }

    @Test fun aRenderedNonHomeRouteIsNotTheDurableHomeHealthWitness() {
        val witness = PresentationDrawWitness()
        assertTrue(witness.drawPresentation())
        assertTrue(witness.presentationDrawn)
        assertFalse(witness.homeDrawn)
        assertFalse(witness.drawPresentation())
        assertTrue(witness.drawHome())
        assertTrue(witness.homeDrawn)
        assertFalse(witness.drawHome())
    }

    @Test fun eachRouteIsHandedOffOnlyAfterDefinitiveConfirmation() {
        val entry = Entry()
        for (route in ProvisionalHomeRoute.entries) {
            assertFalse(handoffProvisionalRoute(entry, false, route))
        }
        assertTrue(entry.routes.isEmpty())
        assertFalse(handoffProvisionalRoute(entry, true, null))
        for (route in ProvisionalHomeRoute.entries) {
            assertTrue(handoffProvisionalRoute(entry, true, route))
        }
        assertEquals(ProvisionalHomeRoute.entries.toList(), entry.routes)
    }
}

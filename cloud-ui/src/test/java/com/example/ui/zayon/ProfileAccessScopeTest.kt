package com.example.ui.zayon

import org.junit.Assert.*
import org.junit.Test

class ProfileAccessScopeTest {
    @Test fun protectedProfileNeverReadsAsVisibleBeforeConfirmation() {
        val scope = Any()
        assertNull(profileForCurrentScope(false, scope, scope, "cached account"))
        assertFalse(profileScopeMatches(false, scope, scope))
        assertEquals("confirmed account", profileForCurrentScope(true, scope, scope, "confirmed account"))
    }

    @Test fun reactivationOrWalletRevisionDoesNotAcceptOldAsyncResults() {
        val old = Any()
        val new = Any()
        assertNull(profileForCurrentScope(true, old, new, "previous account"))
        assertFalse(profileScopeMatches(true, old, new))
        assertNull(profileForCurrentScope(true, null, new, "uninitialized"))
        assertEquals("new account", profileForCurrentScope(true, new, new, "new account"))
    }
}

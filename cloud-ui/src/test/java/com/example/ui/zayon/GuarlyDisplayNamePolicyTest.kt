package com.example.ui.zayon

import org.junit.Assert.*
import org.junit.Test

class GuarlyDisplayNamePolicyTest {
    @Test fun sameRulesForViewAndIdentityController() {
        for (value in listOf("Jo", "   Nome   ", "😀😀", "", "a", "x".repeat(33), "abc\u0000", "a\u200db")) {
            assertEquals(GuarlyIdentityStore.validDisplayName(value), GuarlyDisplayNamePolicy.validDisplayName(value))
        }
        assertTrue(GuarlyDisplayNamePolicy.validDisplayName("Jonatha"))
        assertFalse(GuarlyDisplayNamePolicy.validDisplayName("ab\u0000"))
        assertFalse(GuarlyDisplayNamePolicy.validDisplayName("x".repeat(33)))
    }
}

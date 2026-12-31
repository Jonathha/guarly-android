package com.example.license

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CommercialAccessDiagnosticTest {
    @Test fun onlyActiveDefinitiveAccessReportsConfirmedSession() {
        assertEquals("Sessão confirmada", CommercialAccess.ACTIVE.acceptedDiagnostic(false))
        assertEquals("KEY confirmada; verificando integridade", CommercialAccess.ACTIVE.acceptedDiagnostic(true))
        for (access in CommercialAccess.entries.filter { it != CommercialAccess.ACTIVE }) {
            for (provisional in listOf(false, true)) {
                assertFalse(access.acceptedDiagnostic(provisional).contains("Sessão confirmada"))
            }
        }
        assertEquals("KEY confirmada; período gratuito encerrado", CommercialAccess.TRIAL_EXHAUSTED.acceptedDiagnostic(false))
        assertEquals("KEY confirmada; plano expirado", CommercialAccess.PLAN_EXPIRED.acceptedDiagnostic(false))
        assertEquals("KEY confirmada; acesso comercial não confirmado", CommercialAccess.UNAVAILABLE.acceptedDiagnostic(false))
    }
}

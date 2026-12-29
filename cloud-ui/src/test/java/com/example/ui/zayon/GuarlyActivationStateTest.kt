package com.example.ui.zayon

import com.example.data.shizuku.ShizukuStatus
import org.junit.Assert.*
import org.junit.Test

class GuarlyActivationStateTest {
    private val strings = portugueseProfileStrings()
    @Test fun onlyExistingShizukuActionsAreOffered() {
        for (status in ShizukuStatus.entries) for (launchable in listOf(false,true)) {
            val state = GuarlyActivationState(status,false,false,launchable)
            assertEquals(listOf("Shizuku","ADB","Root"),state.rows(strings).map { it.first })
            assertEquals(status.label,state.rows(strings).first().second)
            assertEquals(when(status) {
                ShizukuStatus.NO_PERMISSION -> "Autorizar Shizuku"
                ShizukuStatus.DISCONNECTED -> if (launchable) "Abrir Shizuku" else null
                else -> null
            },state.actionLabel(strings))
        }
    }

    @Test fun passiveStatusesDoNotClaimUnknownAccess() {
        val initial = GuarlyActivationState(ShizukuStatus.UNAVAILABLE,false,false,false)
        assertEquals("Sem conexão confirmada",initial.rows(strings)[1].second)
        assertEquals("Sem autorização confirmada",initial.rows(strings)[2].second)
        val known = initial.copy(rootAuthorized=true,adbConnected=true)
        assertEquals("Conexão conhecida",known.rows(strings)[1].second)
        assertEquals("Autorização conhecida",known.rows(strings)[2].second)
        assertNull(known.actionLabel(strings))
    }
}

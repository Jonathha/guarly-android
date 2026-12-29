package com.example.license

import org.junit.Assert.*
import org.junit.Test

class RustKeyRenderHealthTest {
    @Test fun laterIncompatibleFramePermanentlyStopsNativeSelectionAndReportsOnce() {
        var rejected = 0
        val health = RustKeyRenderHealth { rejected++ }
        assertFalse(health.failed)
        assertTrue(health.fail())
        assertTrue(health.failed)
        assertFalse(health.fail())
        assertEquals(1, rejected)
    }

    @Test fun storageReportingFailureCannotReenableFailedRenderer() {
        val health = RustKeyRenderHealth { error("storage unavailable") }
        assertTrue(health.fail())
        assertTrue(health.failed)
        assertFalse(health.fail())
    }
}

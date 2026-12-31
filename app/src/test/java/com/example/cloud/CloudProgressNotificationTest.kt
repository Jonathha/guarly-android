package com.example.cloud

import org.junit.Assert.*
import org.junit.Test

class CloudProgressNotificationTest {
    private fun display(bytes: Long, total: Long) = cloudProgressDisplay(bytes, total) { "$it B" }

    @Test fun progressTextAndBarAgree() {
        val p = display(124, 200)
        assertEquals("124 B de 200 B · 62%", p.text)
        assertEquals(62, p.percent)
        assertFalse(p.indeterminate)
    }
    @Test fun cachedBytesCountAsPrepared() {
        assertEquals(75, display(75, 100).percent)
    }
    @Test fun clampsInvalidAndCompleteValues() {
        assertEquals("0 B de 20 B · 0%", display(-1, 20).text)
        assertEquals("20 B de 20 B · 100%", display(21, 20).text)
        assertEquals(100, display(20, 20).percent)
    }
    @Test fun unknownSizeDoesNotInventPercentage() {
        val p = display(0, 0)
        assertTrue(p.indeterminate)
        assertEquals("Preparando atualização…", p.text)
        assertEquals(0, p.percent)
    }
    @Test fun noOverflowOrPrematureCompletionForLargeTotals() {
        assertEquals(99, display(Long.MAX_VALUE - 1, Long.MAX_VALUE).percent)
        assertEquals(100, display(Long.MAX_VALUE, Long.MAX_VALUE).percent)
    }
}

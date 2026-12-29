package com.example.ui.zayon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLocalReadTest {
    @Test fun pendingLibraryStartsBeforeResumedButRefreshKeepsForegroundPolicy() {
        val pending = HomeLocalRead.pending<List<String>>()
        assertTrue(pending.shouldReadLibrary(false))
        assertEquals(HomeLocalReadStatus.PENDING, pending.status)
        assertNull(pending.value)
        val resolved = pending.resolved(listOf("installed.game"))
        assertFalse(resolved.shouldReadLibrary(false))
        assertTrue(resolved.shouldReadLibrary(true))
    }

    @Test fun initialFailureDoesNotInventEmptyLibrary() {
        val failed = HomeLocalRead.pending<List<String>>().unavailable()
        assertEquals(HomeLocalReadStatus.UNAVAILABLE, failed.status)
        assertNull(failed.value)
        assertFalse(failed.shouldReadLibrary(false))
        assertTrue(failed.shouldReadLibrary(true))
        val empty = failed.resolved(emptyList())
        assertEquals(HomeLocalReadStatus.RESOLVED, empty.status)
        assertEquals(emptyList<String>(), empty.value)
    }

    @Test fun transientFailureKeepsPreviouslyObservedLibraryAndCanRecover() {
        val rows = listOf("existing.game")
        val known = HomeLocalRead.pending<List<String>>().resolved(rows)
        val failed = known.unavailable()
        assertEquals(HomeLocalReadStatus.UNAVAILABLE, failed.status)
        assertSame(rows, failed.value)
        val recovered = failed.resolved(listOf("new.game"))
        assertEquals(HomeLocalReadStatus.RESOLVED, recovered.status)
        assertEquals(listOf("new.game"), recovered.value)
    }

    @Test fun accountFailureNeverRetainsPreviousWallet() {
        val known = HomeAccountRead.pending<String>(10).resolved("previous account/balance")
        assertEquals("previous account/balance", known.visibleValue(10))
        assertEquals("—", known.unavailable("—").visibleValue(10))
    }

    @Test fun previousAccountAndLateReadAreInvisibleAfterCacheRevisionChanges() {
        val reading = HomeAccountRead.pending<String>(10)
        val old = reading.resolved("prior KEY")
        assertNull(old.visibleValue(11))
        assertNull(reading.unavailable("—").visibleValue(11))
        val fresh = HomeAccountRead.pending<String>(11)
        assertNull(fresh.visibleValue(11))
        assertEquals("new KEY", fresh.resolved("new KEY").visibleValue(11))
        assertEquals("—", fresh.unavailable("—").visibleValue(11))
    }

    @Test fun initialBindingReportedOncePerViewWithoutWaitingForData() {
        val binding = HomeInitialBinding<Any>()
        val first = Any()
        val pending = HomeLocalRead.pending<List<String>>()
        assertEquals(HomeLocalReadStatus.PENDING, pending.status)
        assertTrue(binding.claim(first))
        assertFalse(binding.claim(first))
        assertFalse(binding.claim(first)) // later account/library refresh
        binding.release(first)
        val recreated = Any()
        assertTrue(binding.claim(recreated))
        assertFalse(binding.claim(recreated))
    }
}

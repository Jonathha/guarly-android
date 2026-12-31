package com.example.license

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProcessForegroundEntriesTest {
    @Test fun foregroundStateTracksProcessNotRepeatedStarts() {
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }
        val process = ProcessForegroundEntries
        process.onStop(owner)
        try {
            assertFalse(process.isForeground())
            assertFalse(process.foreground.value)
            process.onStart(owner)
            val entry = process.entry.value
            assertTrue(process.isForeground())
            assertTrue(process.foreground.value)
            repeat(10) { process.onStart(owner) }
            assertEquals(entry, process.entry.value)
            process.onStop(owner)
            assertFalse(process.isForeground())
            assertFalse(process.foreground.value)
            assertEquals(entry, process.entry.value)
            process.onStop(owner)
            process.onStart(owner)
            assertTrue(process.foreground.value)
            assertEquals(entry + 1L, process.entry.value)
        } finally {
            process.onStop(owner)
        }
    }
}

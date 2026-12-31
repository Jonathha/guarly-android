package com.example.data.net

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class BoundedJsonResponseTest {
    @Test fun emptyAndMissingResponsesPreserveExistingShape() {
        assertEquals("", BoundedJsonResponse.read(null, 8))
        assertEquals("", BoundedJsonResponse.read(ByteArrayInputStream(byteArrayOf()), 8))
    }
    @Test fun exactByteBoundaryAndUtf8() {
        val text = "áé"
        assertEquals(text, BoundedJsonResponse.read(ByteArrayInputStream(text.toByteArray()), 4))
        assertThrows(JsonResponseTooLarge::class.java) {
            BoundedJsonResponse.read(ByteArrayInputStream(text.toByteArray()), 3)
        }
    }
    @Test fun overflowClosesStreamWithoutConsumingTheRemainder() {
        var consumed = 0
        var closed = false
        val source = object : InputStream() {
            override fun read(): Int { consumed++; return 'a'.code }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                repeat(len) { b[off + it] = 'a'.code.toByte() }
                consumed += len
                return len
            }
            override fun close() { closed = true }
        }
        assertThrows(JsonResponseTooLarge::class.java) { BoundedJsonResponse.read(source, 16) }
        assertEquals(17, consumed)
        assertTrue(closed)
    }
    @Test fun zeroLengthReadCannotLoopForever() {
        val stream = object : InputStream() {
            var read = false
            override fun read(b: ByteArray, off: Int, len: Int) = 0
            override fun read(): Int = if (read) -1 else { read = true; 'a'.code }
        }
        assertEquals("a", BoundedJsonResponse.read(stream, 1))
    }
    @Test fun invalidLimitRejected() {
        assertThrows(IllegalArgumentException::class.java) { BoundedJsonResponse.read(null, 0) }
        assertThrows(IllegalArgumentException::class.java) {
            BoundedJsonResponse.read(null, BoundedJsonResponse.NORMAL_BYTES + 1)
        }
    }
    @Test fun exceptionsDoNotBecomeOfflineTransportErrors() {
        val failure: Exception = JsonResponseTooLarge()
        assertFalse(failure is java.io.IOException)
    }
}

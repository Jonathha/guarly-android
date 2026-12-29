package com.example.license

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BasePatchFontsTest {
    private val verified = File("verified-update-font")

    @Test fun noCorrectionRetainsExactInstalledFamily() {
        val installed = Any()
        val result = BasePatchFonts.selectFont<Any>(null, { fail("decode"); Any() },
            { installed }, { fail("report") }, { fail("reject") })
        assertSame(installed, result)
    }

    @Test fun verifiedFontIsDecodedAndReported() {
        val patched = Any()
        val events = mutableListOf<String>()
        val result = BasePatchFonts.selectFont(verified, { assertEquals(verified, it); events += "decode"; patched },
            { error("must not fallback") },
            { assertEquals(verified, it); events += "report" }, { fail("reject") })
        assertSame(patched, result)
        assertEquals(listOf("decode", "report"), events)
    }

    @Test fun malformedFontRejectsAndKeepsInstalledFamily() {
        val installed = Any()
        val events = mutableListOf<String>()
        val result = BasePatchFonts.selectFont<Any>(verified,
            { events += "decode"; error("invalid ttf") }, { events += "fallback"; installed },
            { fail("report") }, { events += "reject" })
        assertSame(installed, result)
        assertEquals(listOf("decode", "reject", "fallback"), events)
    }

    @Test fun reportFailureDoesNotSubstituteAnotherTypeface() {
        val decoded = Any()
        val result = BasePatchFonts.selectFont(verified, { decoded }, { Any() },
            { error("storage") }, { fail("reject") })
        assertSame(decoded, result)
    }
}

package com.example.data.logs

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the actual logger using Android's ICU regex implementation, not desktop Java. */
@RunWith(AndroidJUnit4::class)
class AppLogSanitizationInstrumentedTest {
    @Test
    fun appStartupAndExportRedactAndroidIcuPatterns() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AppLogStore.install(context)
        val synthetic = "Android ICU check HTTP 403 " +
            "key=KEY-A1B2 token=privateSyntheticToken user@example.test " +
            "(01:23:45:67:89:ab,ab-cd-ef-12-34-56) " +
            "10.0.0.1,192.168.0.2 [2001:db8::1] [::1] [2001:db8:1:2:3:4:5:6] " +
            "/data/user/0/private.app/files/local-secret C:\\Users\\private-user\\document.txt " +
            "https://private.example.test/path?key=synthetic " +
            "123e4567-e89b-12d3-a456-426614174000 blob=" + "aB".repeat(24)
        AppLogStore.milestone("icu-test", synthetic,
            IllegalStateException("arbitrary synthetic exception message"))
        val text = AppLogStore.buildCopyPayload(context).text
        assertTrue("Diagnostic event missing on Android", text.contains("Android ICU check HTTP 403"))
        assertTrue("Adjacent MAC separators lost", text.contains("([ENDERECO],[ENDERECO])"))
        assertTrue("Adjacent IPv4 separators lost", text.contains("[ENDERECO],[ENDERECO]"))
        assertTrue("IPv6 redaction missing", text.contains("[[ENDERECO]] [[ENDERECO]] [[ENDERECO]]"))
        for (secret in listOf("KEY-A1B2", "privateSyntheticToken", "user@example.test",
            "01:23:45:67:89:ab", "ab-cd-ef-12-34-56", "10.0.0.1", "192.168.0.2", "2001:db8::1",
            "2001:db8:1:2:3:4:5:6", "local-secret", "private-user", "private.example.test",
            "123e4567-e89b", "aB".repeat(24), "arbitrary synthetic exception message")) {
            assertFalse("Synthetic sensitive field escaped Android redaction", text.contains(secret))
        }
    }
}

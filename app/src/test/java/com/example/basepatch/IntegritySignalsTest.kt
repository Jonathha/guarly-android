package com.example.basepatch

import org.junit.Assert.*
import org.junit.Test

class IntegritySignalsTest {
    private val baseline = IntegritySignals.installedObservation
    private fun parse(text: String) = IntegritySignals.parse(text.toByteArray(Charsets.UTF_8))
    private fun profile(value: String) = parse("""{"schema":1,"rootArtifacts":["$value"]}""")

    @Test fun strictProfileCanOnlySupplementInstalledDetection() {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su",
            "/product/bin/su", "/system/xbin/daemonsu", "/system/app/Superuser.apk",
            "/data/adb/magisk", "/data/adb/ksu", "/data/adb/ap", "/sbin/.magisk")
        assertEquals(paths,baseline.rootArtifacts)
        val additional = profile("/data/adb/test-marker")
        assertTrue(paths.all { expected -> additional.observesRoot { it == expected } })
        assertTrue(additional.observesRoot { it == "/data/adb/test-marker" })
        assertFalse(baseline.observesRoot { it == "/data/adb/test-marker" })
        assertFalse(additional.observesRoot {
            if (it == "/data/adb/test-marker") throw SecurityException("marker unavailable")
            false
        })
        assertEquals(listOf("/sbin/a","/product/bin/b"),
            parse(""" { "rootArtifacts" : ["/sbin/a", "/product/bin/b"], "schema":1 } """).rootArtifacts)
    }

    @Test fun preTrustReadDoesNotPinOrConsumeThePendingProfile() {
        val process = IntegritySignalSelection()
        val first = profile("/data/adb/first-marker")
        val second = profile("/sbin/next-marker")
        assertSame(baseline,process.current { baseline })
        var selected = 0
        process.pin({ baseline }) { selected++; first }
        assertSame(first,process.current { baseline })
        process.pin({ baseline }) { selected++; second }
        assertEquals(1,selected)
        assertSame(first,process.current { baseline })
        val nextProcess = IntegritySignalSelection()
        assertSame(baseline,nextProcess.current { baseline })
        nextProcess.pin({ baseline }) { second }
        assertSame(second,nextProcess.current { baseline })
        val offline = IntegritySignalSelection()
        offline.pin({ baseline }) { null }
        offline.pin({ baseline }) { first }
        assertSame(baseline,offline.current { baseline })
    }

    @Test fun unsafeOrAmbiguousDataIsRejected() {
        val maximum = """{"schema":1,"rootArtifacts":[${(1..64).joinToString(",") { "\"/sbin/m$it\"" }}]}"""
        assertEquals(64,parse(maximum).rootArtifacts.size)
        val invalid = listOf(
            """{"schema":2,"rootArtifacts":["/sbin/su"]}""",
            """{"schema":1,"schema":1,"rootArtifacts":["/sbin/su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/su"],"allowRoot":true}""",
            """{"schema":1,"rootArtifacts":["/sbin/su","/sbin/su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/su",]}""",
            """{"schema":1,"rootArtifacts":[]}""",
            """{"schema":1,"rootArtifacts":["/sbin/../su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/./su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin//su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/su/"]}""",
            """{"schema":1,"rootArtifacts":["/data/user/0/com.example"]}""",
            """{"schema":1,"rootArtifacts":["/proc/self/maps"]}""",
            """{"schema":1,"rootArtifacts":["relative/su"]}""",
            """{"schema":1,"rootArtifacts":["\/sbin/su"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/sué"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/a/b/c/d/e/f/g/h"]}""",
            """{"schema":1,"rootArtifacts":["/sbin/${"a".repeat(193)}"]}""",
            """{"schema":1,"rootArtifacts":[${(1..65).joinToString(",") { "\"/sbin/m$it\"" }}]}""",
            """{"schema":1,"rootArtifacts":["/sbin/su"]}""" + " ".repeat(8192)
        )
        invalid.forEach { text ->
            assertThrows(IllegalArgumentException::class.java) { parse(text) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            IntegritySignals.read(ByteArray(8193).inputStream())
        }
    }
}

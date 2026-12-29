package com.example.cloud

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Application
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CloudLivePresentationTest {
    private fun parse(json: String) = CloudPresentationParser.parse(json.toByteArray())
    @Test fun strictSchemaUtf16AndImmutableMaps() {
        assertTrue(parse("""{"schemaVersion":1,"labels":{}}""").isEmpty())
        val labels = parse("""{"labels":{"home.title":{"pt":"${"😀".repeat(60)}","default":"Home"}},"schemaVersion":1}""")
        assertEquals(120, labels.getValue("home.title").getValue("pt").length)
        assertThrows(UnsupportedOperationException::class.java) { (labels as MutableMap).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (labels.getValue("home.title") as MutableMap).clear() }
        val invalid = listOf(
            """{"schemaVersion":1,"schemaVersion":1,"labels":{}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"A"},"home":{"pt":"B"}}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"A","pt":"B"}}}""",
            """{"schemaVersion":1,"labels":{"home":{"fr":"A"}}}""",
            """{"schemaVersion":1,"labels":{"home":{}}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"a\u0000b"}}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"a\u0080b"}}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"\ud800"}}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":"${"😀".repeat(61)}"}}}""",
            """{"schemaVersion":1,"labels":{},"action":"run"}""",
            """{"schemaVersion":"1","labels":{}}""",
            """{"schemaVersion":1,"labels":{"home":{"pt":123}}}""",
            """{"schemaVersion":1,"labels":{}}{}"""
        )
        invalid.forEach { text -> assertTrue("accepted $text",runCatching { parse(text) }.isFailure) }
    }

    @Test fun actualLabelFileMustMatchSignedHashAndSizeBeforeUse() {
        val text = """{"schemaVersion":1,"labels":{"home.title":{"pt":"Início"}}}"""
        val bytes = text.toByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val file = File.createTempFile("presentation",".json")
        try {
            file.writeBytes(bytes)
            val plan = CloudPresentationDescriptor(digest,bytes.size.toLong())
            assertEquals("Início",CloudPresentationParser.parseFile(file,plan)["home.title"]?.get("pt"))
            file.writeBytes(bytes.copyOf().also { it[it.lastIndex]=' '.code.toByte() })
            assertTrue(runCatching { CloudPresentationParser.parseFile(file,plan) }.isFailure)
        } finally { file.delete() }
    }

    @Test fun compatibleLabelsCanChangeWithoutReplacingPinnedUiAndRevocationClears() {
        val old = parse("""{"schemaVersion":1,"labels":{"home.title":{"pt":"Antes"}}}""")
        val updated = parse("""{"schemaVersion":1,"labels":{"home.title":{"pt":"Depois"}}}""")
        CloudLivePresentation.publish(old)
        try {
            assertTrue(CloudPresentationPolicy.compatible("ui-original","ui-original"))
            CloudLivePresentation.publish(updated)
            assertEquals(updated,CloudLivePresentation.labels.value)
            // Mixed incompatible executable remains staged; current labels stay valid.
            assertFalse(CloudPresentationPolicy.compatible("ui-original","ui-novo"))
            assertEquals(updated,CloudLivePresentation.labels.value)
            assertFalse(CloudPresentationPolicy.compatible(null,"ui-novo"))
        } finally { CloudLivePresentation.clear() }
        assertTrue(CloudLivePresentation.labels.value.isEmpty())
    }

    @Test fun definitivePreparationDenialIsNotARecoverableProofOrCandidateError() {
        assertTrue(CloudSignalPolicy.definitiveSessionDenied(403,"KEY_DENIED"))
        assertTrue(CloudSignalPolicy.definitiveSessionDenied(403,"SESSION_DENIED"))
        for (code in listOf("CLOUD_PROOF_INVALID","CLOUD_CONFIRM_REQUIRED","CLOUD_CONFIRM_INVALID",
            "CLOUD_PROOF_REQUIRED","KEY_DENIED_OTHER","")) {
            assertFalse(CloudSignalPolicy.definitiveSessionDenied(403,code))
        }
        assertFalse(CloudSignalPolicy.definitiveSessionDenied(503,"KEY_DENIED"))
        assertFalse(CloudSignalPolicy.definitiveSessionDenied(401,"DOWNLOAD_GRANT_EXPIRED"))
    }

    @Test fun socketPushAndRecoveryTimingNeverPollOnHealthyIntegrityCadence() {
        val last = 10_000L
        fun due(now:Long, healthy:Boolean = true, pending:Boolean=false, busy:Boolean=false,
                expired:Boolean=false, retry:Boolean=false, retryAt:Long=0) =
            CloudLiveTiming.signalDue(now,last,healthy,pending,busy,expired,retry,retryAt)
        assertFalse(due(last+60_000)) // independent local integrity only
        assertTrue(due(last+300_000)) // conservative missed event catchup
        assertTrue(due(last+60_000,healthy=false))
        assertFalse(due(last+100,pending=true))
        assertEquals(900L,CloudLiveTiming.pendingDelay(last+100,last,true,false,0))
        assertTrue(due(last+1000,pending=true))
        assertFalse(due(last+1000,pending=true,busy=true))
        assertTrue(due(last+10,expired=true))
        assertFalse(due(last+2000,pending=true,retry=true,retryAt=last+10000))
        assertTrue(due(last+10000,retry=true,retryAt=last+10000))
        assertEquals(10_000L,CloudLiveTiming.retryDelay(1))
        assertEquals(30_000L,CloudLiveTiming.retryDelay(2))
        assertEquals(60_000L,CloudLiveTiming.retryDelay(99))
    }
}

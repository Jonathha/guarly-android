package com.example.license

import com.example.license.IntegrityReportQueue.Delivery
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class IntegrityReportDeliveryTest {
    private val accepted=JSONObject().put("success",true).put("accepted",true)
    @Test fun offlineAndLostResponseKeepIdenticalRecordUntilConfirmedAck() {
        val queue=linkedMapOf("report-id" to "synthetic signed report")
        val attempted=mutableListOf<String>()
        var response=Delivery.RETRY
        fun run(online:Boolean)=IntegrityReportQueue.drainBatch(queue.toList(), {online},
            { attempted+=it;response },{queue.remove(it)!=null},{error("unexpected rejection")})
        assertFalse(run(false));assertTrue(attempted.isEmpty());assertEquals(1,queue.size)
        assertFalse(run(true));assertEquals(1,queue.size)
        response=IntegrityReportQueue.classify(200,accepted)
        assertTrue(run(true));assertTrue(queue.isEmpty())
        assertEquals(listOf("synthetic signed report","synthetic signed report"),attempted)
    }
    @Test fun missingOrMalformedAcceptanceNeverRemovesEvidence() {
        assertEquals(Delivery.RETRY,IntegrityReportQueue.classify(200,null))
        assertEquals(Delivery.RETRY,IntegrityReportQueue.classify(200,JSONObject().put("success",true)))
        assertEquals(Delivery.RETRY,IntegrityReportQueue.classify(503,accepted))
        assertEquals(Delivery.RETRY,IntegrityReportQueue.classify(429,null))
        assertEquals(Delivery.REJECTED,IntegrityReportQueue.classify(403,null))
    }
    @Test fun ackWriteFailureAndPermanentRefusalDoNotDiscardPayload() {
        val record=listOf("id" to "unchanged")
        var rejected=false
        assertFalse(IntegrityReportQueue.drainBatch(record,{true},{Delivery.ACCEPTED},{false},{error("unexpected")}))
        assertTrue(IntegrityReportQueue.drainBatch(record,{true},{Delivery.REJECTED},{error("no positive ack")},{rejected=true;true}))
        assertTrue(rejected);assertEquals("unchanged",record.single().second)
    }
}

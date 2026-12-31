package com.example.license

import android.content.Context
import android.app.job.JobInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated instrumentation fixture. No production endpoint or real license. */
@RunWith(AndroidJUnit4::class)
class IntegrityReportStorageTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun encryptedQueuePersistsAndAcknowledges() {
        val id=UUID.randomUUID().toString()
        val entry="integrity_report_$id"
        val body="""{"test":"synthetic-only"}"""
        try {
            assertTrue(LicenseStorage.enqueueIntegrityReport(context,id,body))
            assertTrue(LicenseStorage.enqueueIntegrityReport(context,id,body))
            assertFalse(LicenseStorage.enqueueIntegrityReport(context,id,"different"))
            val reopened=context.createPackageContext(context.packageName,0)
            val raw=reopened.getSharedPreferences("license_vault",Context.MODE_PRIVATE).getString(entry,null)
            assertNotNull(raw)
            assertFalse(raw!!.contains(body))
            assertEquals(listOf(entry to body),LicenseStorage.pendingIntegrityReports(reopened).filter{it.first==entry})
            assertTrue(LicenseStorage.markIntegrityReportRejected(reopened,entry))
            assertTrue(reopened.getSharedPreferences("license_vault",Context.MODE_PRIVATE).contains(entry))
            assertTrue(LicenseStorage.pendingIntegrityReports(reopened).none{it.first==entry})
            assertTrue(LicenseStorage.acknowledgeIntegrityReport(reopened,entry))
            assertFalse(reopened.getSharedPreferences("license_vault",Context.MODE_PRIVATE).contains(entry))
        } finally { LicenseStorage.acknowledgeIntegrityReport(context,entry) }
    }
    @Test fun keepsUnreadableFixtureWithoutRepeatedDelivery() {
        val entry="integrity_report_${UUID.randomUUID()}"
        val prefs=context.getSharedPreferences("license_vault",Context.MODE_PRIVATE)
        try {
            assertTrue(prefs.edit().putString(entry,"synthetic-unreadable-fixture").commit())
            assertTrue(LicenseStorage.pendingIntegrityReports(context).none{it.first==entry})
            assertTrue(prefs.contains(entry))
            assertTrue(prefs.getBoolean(entry.replaceFirst("integrity_report_","integrity_unavailable_"),false))
            assertTrue(LicenseStorage.pendingIntegrityReports(context).none{it.first==entry})
        } finally { LicenseStorage.acknowledgeIntegrityReport(context,entry) }
    }
    /** Run in two separate instrumentations on a disposable emulator: first
     * phase=write, then after terminating that isolated process phase=read.
     * A synthetic payload tests the actual keystore storage, not a live endpoint. */
    @Test fun processRecreatedFixture() {
        val args=InstrumentationRegistry.getArguments()
        val phase=args.getString("integrityFixturePhase")
        org.junit.Assume.assumeTrue(phase=="write"||phase=="read")
        val id=UUID.fromString(checkNotNull(args.getString("integrityFixtureId"))).toString()
        val entry="integrity_report_$id"
        val body="""{"test":"synthetic-process-recreation"}"""
        if(phase=="write") {
            assertTrue(LicenseStorage.enqueueIntegrityReport(context,id,body))
        } else {
            try { assertEquals(listOf(entry to body),LicenseStorage.pendingIntegrityReports(context).filter{it.first==entry}) }
            finally { LicenseStorage.acknowledgeIntegrityReport(context,entry) }
        }
    }
    @Test fun actualVaultSurvivesOfflineAndLostAckUntilAccepted() {
        val entry="integrity_report_${UUID.randomUUID()}"
        val id=entry.removePrefix("integrity_report_")
        val body="""{"test":"synthetic-delivery-fixture"}"""
        val attempts=mutableListOf<String>()
        val reopened=context.createPackageContext(context.packageName,0)
        fun deliver(online:Boolean, response:IntegrityReportQueue.Delivery)=IntegrityReportQueue.drainBatch(
            LicenseStorage.pendingIntegrityReports(reopened).filter{it.first==entry},{online},
            {attempts+=it;response},{LicenseStorage.acknowledgeIntegrityReport(reopened,it)},
            {error("unexpected refusal")})
        try {
            assertTrue(LicenseStorage.enqueueIntegrityReport(context,id,body))
            assertFalse(deliver(false,IntegrityReportQueue.Delivery.RETRY))
            assertTrue(attempts.isEmpty())
            assertFalse(deliver(true,IntegrityReportQueue.Delivery.RETRY))
            assertEquals(listOf(entry to body),LicenseStorage.pendingIntegrityReports(context).filter{it.first==entry})
            assertTrue(deliver(true,IntegrityReportQueue.classify(200,org.json.JSONObject().put("success",true).put("accepted",true))))
            assertEquals(listOf(body,body),attempts)
            assertTrue(LicenseStorage.pendingIntegrityReports(context).none{it.first==entry})
        } finally { LicenseStorage.acknowledgeIntegrityReport(context,entry) }
    }
    @Test fun scheduledRecoveryIsOneShotNetworkConstrained() {
        val job=IntegrityReportQueue.jobInfo(context)
        assertTrue(job.isPersisted)
        assertFalse(job.isPeriodic)
        assertEquals(JobInfo.NETWORK_TYPE_ANY,job.networkType)
        assertEquals(IntegrityReportDeliveryJob::class.java.name,job.service.className)
        // Only in a clean disposable test installation. No fixture data exists
        // and the job cannot make a network request; prove OS registration.
        assertFalse(LicenseStorage.hasDeliverableIntegrityReports(context))
        val scheduler=checkNotNull(context.getSystemService(android.app.job.JobScheduler::class.java))
        try { assertEquals(android.app.job.JobScheduler.RESULT_SUCCESS,scheduler.schedule(job)) }
        finally { scheduler.cancel(job.id) }
    }
}

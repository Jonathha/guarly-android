package com.example.license

import org.junit.Assert.*
import org.junit.Test

class SessionLeaseContractTest {
    private val epoch=1_800_000_000_000L
    private val id="a".repeat(64)
    private val revision="00000000-0000-4000-8000-000000000001"
    private fun contract(phase:String="definitive",issued:Long=epoch,scope:String=id,rev:String=revision) =
        requireNotNull(SessionLeaseContract.create(2,phase,scope,rev,issued,issued+SessionLeaseContract.RENEW_MS,issued+SessionLeaseContract.TTL_MS))

    @Test fun phasePromotionCannotExtendOrChangeScope() {
        val pending=contract("provisional")
        val definitive=contract()
        assertTrue(definitive.confirms(pending))
        assertFalse(contract(scope="b".repeat(64)).confirms(pending))
        assertFalse(contract(issued=epoch+1).confirms(pending))
        assertFalse(pending.confirms(definitive))
    }
    @Test fun renewalOnlyWithinPriorSignedInterval() {
        val old=contract()
        assertFalse(contract(issued=epoch+SessionLeaseContract.RENEW_MS-1).renews(old))
        assertTrue(contract(issued=epoch+SessionLeaseContract.RENEW_MS).renews(old))
        assertFalse(contract(issued=epoch+SessionLeaseContract.TTL_MS).renews(old))
        assertFalse(contract(phase="provisional",issued=epoch+SessionLeaseContract.RENEW_MS).renews(old))
        assertNull(SessionLeaseContract.create(2,"definitive",id,revision,epoch,epoch+1,epoch+SessionLeaseContract.TTL_MS))
        assertNull(SessionLeaseContract.create(3,"definitive",id,revision,epoch,epoch+SessionLeaseContract.RENEW_MS,epoch+SessionLeaseContract.TTL_MS))
    }
    @Test fun actualRenewalSchedulerCountsTwoPerHourAndSixPerThreeHours() {
        var elapsed=0L;var active=contract();var count=0
        while(elapsed<3*60*60_000L) {
            val elapsedDeadline=active.expiresAt-epoch
            elapsed += active.renewalDelay(elapsed,active.expiresAt,elapsedDeadline,elapsedDeadline-elapsed)
            assertTrue(elapsed<elapsedDeadline)
            count++
            if(elapsed==60*60_000L)assertEquals(2,count)
            active=contract(issued=epoch+elapsed)
        }
        assertEquals(6,count)
    }
}

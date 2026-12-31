package com.example.cloud
import org.junit.Assert.*
import org.junit.Test
class NegotiatedLiveTimingTest {
 @Test fun healthyNoPollingAndFallbackAtMostTwelvePerHour() {
    for (connected in listOf(true,false)) {
        var last=0L;var count=0
        for (now in 1000L..3_600_000L step 1000L) {
            if(CloudLiveTiming.negotiatedSignalDue(now,last,connected,false,false,0L,true)) {last=now;count++}
        }
        assertEquals(if(connected)0 else 12,count)
    }
    val budget=NegotiatedBackupBudget(0L)
    var signal=0;var reconnect=0
    for(now in 1000L..3_600_000L step 1000L) budget.due(now,false,true)?.let {
        if(it==NegotiatedBackupBudget.Action.SIGNAL)signal++ else reconnect++
        budget.record(now,it)
    }
    assertEquals(6,signal);assertEquals(6,reconnect);assertEquals(14,signal+reconnect+2)
    assertNull(budget.due(3_900_000L,true,true))
    assertNull(budget.due(3_900_000L,false,false))
    assertFalse(CloudLiveTiming.negotiatedSignalDue(600_000L,0L,false,false,false,0L,false))
    assertTrue(CloudLiveTiming.negotiatedSignalDue(600_000L,0L,true,true,false,0L,true))
    assertFalse(CloudLiveTiming.negotiatedSignalDue(600_000L,0L,true,false,false,0L,true))
 }
}

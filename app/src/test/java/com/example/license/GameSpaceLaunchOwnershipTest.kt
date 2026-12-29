package com.example.license

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class GameSpaceLaunchOwnershipTest {
    @Test fun concurrentActivitiesAcquireExactlyOneReservation() {
        val guard = GameSpaceLaunchOwnership()
        val workers = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        try {
            val attempts = (1..32).map {
                workers.submit<GameSpaceLaunchOwnership.Attempt?> {
                    start.await()
                    guard.acquire()
                }
            }
            start.countDown()
            val winners = attempts.mapNotNull { it.get(5, TimeUnit.SECONDS) }
            assertEquals(1, winners.size)
            winners.single().finishIfUnprepared()
            assertNotNull(guard.acquire())
        } finally {
            workers.shutdownNow()
        }
    }

    @Test fun cancelledRequestRetainsOwnershipUntilWorkerStops() {
        val guard = GameSpaceLaunchOwnership()
        val old = checkNotNull(guard.acquire())
        assertTrue(old.cancelBeforeDispatch())
        assertFalse(old.markPrepared())
        assertNull(guard.acquire())
        old.finishIfUnprepared()
        assertNotNull(guard.acquire())
    }

    @Test fun cancelledBeforeCoroutineStartsCanReleaseViaCompletion() {
        val guard = GameSpaceLaunchOwnership()
        checkNotNull(guard.acquire()).finishIfUnprepared()
        assertNotNull(guard.acquire())
    }

    @Test fun stoppedActivityWaitsForGraphicsCleanup() {
        val guard = GameSpaceLaunchOwnership()
        val attempt = checkNotNull(guard.acquire())
        assertTrue(attempt.markPrepared())
        assertTrue(attempt.beginGraphics())
        assertTrue(attempt.cancelBeforeDispatch())
        assertFalse(attempt.canPrepareGraphics())
        assertFalse(attempt.beginDispatch())
        assertNull(guard.acquire())
        attempt.finishGraphics()
        assertNotNull(guard.acquire())
    }

    @Test fun noSecondDispatchAndNoReleaseUntilBothCleanupAndSettlementFinish() {
        val guard = GameSpaceLaunchOwnership()
        val attempt = checkNotNull(guard.acquire())
        assertTrue(attempt.markPrepared())
        assertTrue(attempt.beginGraphics())
        assertTrue(attempt.beginDispatch())
        assertFalse(attempt.beginDispatch())
        assertFalse(attempt.cancelBeforeDispatch())
        attempt.beginSettlement()
        attempt.finishPreparation()
        attempt.finishSettlement()
        assertNull(guard.acquire())
        attempt.finishGraphics()
        val next = checkNotNull(guard.acquire())
        attempt.finishGraphics()
        attempt.finishSettlement()
        attempt.finishIfUnprepared()
        assertNull(guard.acquire())
        next.finishIfUnprepared()
        assertNotNull(guard.acquire())
    }

    @Test fun normalLaunchWithoutGraphicsRetainsOwnershipUntilSettlement() {
        val guard = GameSpaceLaunchOwnership()
        val attempt = checkNotNull(guard.acquire())
        assertTrue(attempt.markPrepared())
        assertTrue(attempt.beginDispatch())
        attempt.beginSettlement()
        attempt.finishPreparation()
        assertNull(guard.acquire())
        attempt.finishSettlement()
        assertNotNull(guard.acquire())
    }

    @Test fun preparationFailureReleasesOnlyOwnReservation() {
        val guard = GameSpaceLaunchOwnership()
        val attempt = checkNotNull(guard.acquire())
        attempt.finishIfUnprepared()
        val next = checkNotNull(guard.acquire())
        attempt.finishIfUnprepared()
        assertFalse(attempt.markPrepared())
        assertNull(guard.acquire())
        next.finishIfUnprepared()
        assertNotNull(guard.acquire())
    }
}

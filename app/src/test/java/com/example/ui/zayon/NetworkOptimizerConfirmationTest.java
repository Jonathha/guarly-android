package com.example.ui.zayon;

import com.example.cloud.features.CloudNetworkPolicy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import static org.junit.Assert.*;

public class NetworkOptimizerConfirmationTest {
    @Test public void absentNetworkPollsAtMostSixteenTimesInEightSeconds() {
        AtomicLong time = new AtomicLong();
        AtomicInteger polls = new AtomicInteger();
        AtomicInteger sleeps = new AtomicInteger();
        assertFalse(CloudNetworkPolicy.awaitConfirmation(() -> {
            polls.incrementAndGet();
            // Represents getActiveNetwork() returning null.
            return false;
        }, () -> false, time::get, millis -> {
            assertEquals(500, millis);
            sleeps.incrementAndGet();
            time.addAndGet(millis);
        }));
        assertEquals(16, polls.get());
        assertEquals(16, sleeps.get());
        assertEquals(8000, time.get());
    }

    @Test public void disappearedNetworkRecoversWithoutBusyLoop() {
        AtomicLong time = new AtomicLong();
        AtomicInteger polls = new AtomicInteger();
        assertTrue(CloudNetworkPolicy.awaitConfirmation(() -> {
            int number = polls.incrementAndGet();
            if (number == 1) throw new IllegalStateException("network disappeared");
            return number == 3;
        }, () -> false, time::get, time::addAndGet));
        assertEquals(3, polls.get());
        assertEquals(1000, time.get());
    }

    @Test public void confirmedNetworkDoesNotWait() {
        AtomicLong time = new AtomicLong();
        assertTrue(CloudNetworkPolicy.awaitConfirmation(() -> true, () -> false,
                time::get, time::addAndGet));
        assertEquals(0, time.get());
    }

    @Test public void destroyedStopsPollingAtNextInterval() {
        AtomicLong time = new AtomicLong();
        AtomicBoolean destroyed = new AtomicBoolean();
        AtomicInteger polls = new AtomicInteger();
        assertFalse(CloudNetworkPolicy.awaitConfirmation(() -> {
            polls.incrementAndGet();
            return false;
        }, destroyed::get, time::get, millis -> {
            time.addAndGet(millis);
            destroyed.set(true);
        }));
        assertEquals(1, polls.get());
        assertEquals(500, time.get());
    }
    @Test public void leavingGameOrReplacingOwnerCancelsConfirmation() {
        assertFalse(NetworkOptimizer.confirmationCancelled(true, false, true));
        assertTrue(NetworkOptimizer.confirmationCancelled(false, false, true));
        assertTrue(NetworkOptimizer.confirmationCancelled(true, true, true));
        assertTrue(NetworkOptimizer.confirmationCancelled(true, false, false));
    }
}

package com.example.ui.zayon;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ManualTouchPublicationTest {
    @Test public void staleWorkerCannotEnableAfterUiPause() {
        AtomicLong epoch = new AtomicLong(4L);
        AtomicBoolean enabled = new AtomicBoolean(true);
        synchronized (epoch) {
            epoch.incrementAndGet();
            enabled.set(false);
        }
        assertFalse(ManualTouchPublication.ifCurrent(epoch, 4L, () -> true,
                () -> enabled.set(true)));
        assertFalse(enabled.get());
    }

    @Test public void onlyLatestRotationAndProfilePublish() {
        AtomicLong epoch = new AtomicLong(1L);
        AtomicLong last = new AtomicLong(-1L);
        synchronized (epoch) { epoch.incrementAndGet(); epoch.incrementAndGet(); }
        assertFalse(ManualTouchPublication.ifCurrent(epoch, 1, () -> true, () -> last.set(1)));
        assertFalse(ManualTouchPublication.ifCurrent(epoch, 2, () -> true, () -> last.set(2)));
        assertTrue(ManualTouchPublication.ifCurrent(epoch, 3, () -> true, () -> last.set(3)));
        assertEquals(3, last.get());
        assertFalse(ManualTouchPublication.ifCurrent(epoch, 3, () -> false, () -> last.set(99)));
        assertEquals(3, last.get());
    }

    @Test public void pauseAndCommitCannotInterleaveBetweenCheckAndPublish() throws Exception {
        AtomicLong epoch = new AtomicLong(7L);
        AtomicBoolean enabled = new AtomicBoolean(false);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch uiTrying = new CountDownLatch(1);
        Thread worker = new Thread(() -> ManualTouchPublication.ifCurrent(epoch, 7, () -> true, () -> {
            entered.countDown();
            try {
                if (!release.await(2, TimeUnit.SECONDS)) throw new AssertionError("test release timeout");
            } catch (InterruptedException interrupted) {
                throw new AssertionError(interrupted);
            }
            enabled.set(true);
        }));
        Thread ui = new Thread(() -> {
            uiTrying.countDown();
            synchronized (epoch) {
                epoch.incrementAndGet();
                enabled.set(false);
            }
            paused.countDown();
        });
        worker.start();
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            ui.start();
            assertTrue(uiTrying.await(2, TimeUnit.SECONDS));
            assertFalse(paused.await(50, TimeUnit.MILLISECONDS));
        } finally {
            release.countDown();
            worker.join(2000);
            ui.join(2000);
        }
        assertEquals(0, paused.getCount());
        assertFalse(enabled.get());
        assertFalse(ManualTouchPublication.ifCurrent(epoch, 7, () -> true, () -> enabled.set(true)));
    }
}

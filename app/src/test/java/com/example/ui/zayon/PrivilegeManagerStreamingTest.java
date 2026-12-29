package com.example.ui.zayon;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class PrivilegeManagerStreamingTest {
    private static final ShellProcessHandle HANDLE = new ShellProcessHandle() {
        public boolean alive() { return true; }
        public void close() {}
    };

    private static ShellBackend backend(ShellProcessHandle result, AtomicInteger calls) {
        return new ShellBackend() {
            public int a() { return 2; }
            public iu b(String command) { throw new AssertionError(); }
            public byte[] c(String command) { throw new AssertionError(); }
            public ShellProcessHandle d(String command, ShellLineCallback lines, Runnable end) {
                calls.incrementAndGet();
                return result;
            }
        };
    }

    @Test public void nullStreamFallsThroughToTheNextAlreadyAvailableBackend() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        assertSame(HANDLE, PrivilegeManager.firstStreamingAvailable(
                Arrays.asList(backend(null, first), backend(HANDLE, second)), "fixture", null, null));
        assertEquals(1, first.get());
        assertEquals(1, second.get());
    }

    @Test public void successfulProcessIsNotStartedAgainOnAnotherBackend() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        assertSame(HANDLE, PrivilegeManager.firstStreamingAvailable(
                Arrays.asList(backend(HANDLE, first), backend(HANDLE, second)), "fixture", null, null));
        assertEquals(1, first.get());
        assertEquals(0, second.get());
    }

    @Test public void noOpenedStreamReturnsNull() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        assertNull(PrivilegeManager.firstStreamingAvailable(
                Arrays.asList(backend(null, first), backend(null, second)), "fixture", null, null));
        assertEquals(1, first.get());
        assertEquals(1, second.get());
        assertNull(PrivilegeManager.firstStreamingAvailable(
                java.util.Collections.emptyList(), "fixture", null, null));
    }
}

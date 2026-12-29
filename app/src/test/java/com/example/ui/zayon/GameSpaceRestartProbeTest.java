package com.example.ui.zayon;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class GameSpaceRestartProbeTest {
    private static final String MARKER = "__GUARLY_RESTART_STATUS__:";

    static final class Handle implements ShellProcessHandle {
        final AtomicBoolean closed = new AtomicBoolean();
        @Override public boolean alive() { return !closed.get(); }
        @Override public void close() { closed.set(true); }
    }

    private GameSpaceRestartProbe.Result query(Handle handle, String... output) {
        return GameSpaceRestartProbe.query("test.game", 10123, (command, lines, end) -> {
            assertEquals(GameSpaceRestartProbe.command("test.game", 10123), command);
            assertTrue(command.contains("ps -A -o PID=,UID=,NAME="));
            assertTrue(command.contains("activity -p 'test.game' processes"));
            for (String line : output) lines.b(line);
            end.run();
            return handle;
        }, 50L);
    }

    @Test public void distinguishesRunningStoppedAndUnavailableRatherThanAssumingEmptyOutput() {
        Handle handle = new Handle();
        assertEquals(GameSpaceRestartProbe.Result.RUNNING, query(handle, "41 82", MARKER + "0:ps"));
        assertTrue(handle.closed.get());
        assertEquals(GameSpaceRestartProbe.Result.STOPPED, query(new Handle(), "", MARKER + "1:activity"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, query(new Handle(), MARKER + "0:ps"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, query(new Handle(), "error", MARKER + "1:activity"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, query(new Handle(), "41", MARKER + "1:activity"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, query(new Handle(), MARKER + "2:unverified"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, query(new Handle(), "41"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.query("test.game", 10123, (c, l, e) -> null, 20L));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.query("bad;command", 10123, (c, l, e) -> { fail("Invalid package reached shell"); return null; }, 20L));
    }

    @Test public void stalledStreamReturnsUnknownAndClosesItsHandle() {
        Handle handle = new Handle();
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.query("test.game", 10123, (c, lines, end) -> handle, 20L));
        assertTrue(handle.closed.get());
    }

    @Test public void normalResultDeliveredExactlyOnceAndTimeoutRemoved() {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicInteger count = new AtomicInteger();
        AtomicReference<GameSpaceRestartProbe.Result> delivered = new AtomicReference<>();
        Handle handle = new Handle();
        GameSpaceRestartProbe.start("test.game", 10123, main, (command, lines, end) -> {
            lines.b("57");
            lines.b(MARKER + "0:ps");
            end.run();
            return handle;
        }, Runnable::run, 100L, result -> { count.incrementAndGet(); delivered.set(result); });
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(GameSpaceRestartProbe.Result.RUNNING, delivered.get());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(1, count.get());
        assertTrue(handle.closed.get());
    }

    @Test public void cancelBeforeWorkerStartsNeverTouchesShellOrCallsBack() {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicReference<Runnable> queued = new AtomicReference<>();
        AtomicInteger callback = new AtomicInteger();
        GameSpaceRestartProbe.Request request = GameSpaceRestartProbe.start("test.game", 10123, main,
                (c, l, e) -> { fail("Cancelled worker reached shell"); return null; },
                queued::set, 50L, ignored -> callback.incrementAndGet());
        request.cancel();
        queued.get().run();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(0, callback.get());
    }

    @Test public void lateBackendHandleAfterWatchdogIsClosedAndCannotDeliverAgain() throws Exception {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicInteger callbacks = new AtomicInteger();
        AtomicReference<GameSpaceRestartProbe.Result> delivered = new AtomicReference<>();
        AtomicReference<Thread> worker = new AtomicReference<>();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        Handle handle = new Handle();
        GameSpaceRestartProbe.start("test.game", 10123, main, (c, lines, end) -> {
            entered.countDown();
            // Simulate a Binder open that ignores interruption until it returns.
            boolean interrupted = false;
            while (true) {
                try { release.await(); break; }
                catch (InterruptedException error) { interrupted = true; }
            }
            lines.b("999");
            lines.b(MARKER + "0:ps");
            end.run();
            if (interrupted) Thread.currentThread().interrupt();
            return handle;
        }, task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            worker.set(thread);
            thread.start();
        }, 100L, result -> { callbacks.incrementAndGet(); delivered.set(result); });
        try {
            assertTrue(entered.await(2L, TimeUnit.SECONDS));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(101));
            assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, delivered.get());
            assertEquals(1, callbacks.get());
        } finally {
            release.countDown();
            worker.get().join(2_000L);
        }
        assertFalse(worker.get().isAlive());
        assertTrue(handle.closed.get());
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, callbacks.get());
    }

    @Test public void knownEvidenceArrivesBeforeBlockedTransportCleanup() throws Exception {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicReference<GameSpaceRestartProbe.Result> delivered = new AtomicReference<>();
        AtomicInteger callbacks = new AtomicInteger();
        CountDownLatch closing = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicReference<Thread> worker = new AtomicReference<>();
        GameSpaceRestartProbe.start("test.game", 10123, main, (c, lines, end) -> {
            lines.b("89");
            lines.b(MARKER + "0:activity");
            return new ShellProcessHandle() {
                public boolean alive() { return true; }
                public void close() {
                    closing.countDown();
                    try { release.await(); } catch (InterruptedException ignored) {}
                }
            };
        }, task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            worker.set(thread);
            thread.start();
        }, 100L, result -> { callbacks.incrementAndGet(); delivered.set(result); });
        try {
            assertTrue(closing.await(2L, TimeUnit.SECONDS));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(GameSpaceRestartProbe.Result.RUNNING, delivered.get());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(101));
            assertEquals(1, callbacks.get());
        } finally {
            release.countDown();
            worker.get().join(2000L);
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, callbacks.get());
    }

    @Test public void processMarkersRequirePositivePidAndExplicitCompleteAbsence() {
        assertEquals(GameSpaceRestartProbe.Result.RUNNING,
                GameSpaceRestartProbe.parseOutput("188\n" + MARKER + "0:activity"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.parseOutput("0\n" + MARKER + "0:ps"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.parseOutput("2147483648\n" + MARKER + "0:ps"));
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN,
                GameSpaceRestartProbe.parseOutput("" + MARKER + "1:ps"));
        assertEquals(GameSpaceRestartProbe.Result.STOPPED,
                GameSpaceRestartProbe.parseOutput(MARKER + "1:activity"));
        assertNull(GameSpaceRestartProbe.command("test.game", -1));
        assertFalse(GameSpaceRestartProbe.command("test.game", 10123, false).contains("ps -A -o PID=,UID=,NAME="));
        assertTrue(GameSpaceRestartProbe.command("test.game", 10123, false).contains("packageList={"));
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> ShellProcessHandle checkedTransportFailure(Throwable error) throws T {
        throw (T) error;
    }

    @Test public void checkedShizukuOpenFailureReturnsImmediatelyInsteadOfWaitingForWatchdog() {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicReference<GameSpaceRestartProbe.Result> delivered = new AtomicReference<>();
        AtomicInteger count = new AtomicInteger();
        GameSpaceRestartProbe.start("test.game", 10123, main,
                (command, lines, end) -> checkedTransportFailure(new java.io.IOException("fixture")),
                Runnable::run, 8_000L, result -> { delivered.set(result); count.incrementAndGet(); });
        shadowOf(Looper.getMainLooper()).idle(); // no advancement of the 8s watchdog
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, delivered.get());
        assertEquals(1, count.get());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9));
        assertEquals(1, count.get());
    }

    @Test public void secondProbeCanCompleteWhileFirstTransportCloseIsBlocked() throws Exception {
        Handler main = new Handler(Looper.getMainLooper());
        java.util.concurrent.ThreadPoolExecutor worker = GameSpaceRestartProbe.newWorker();
        CountDownLatch closing = new CountDownLatch(1), release = new CountDownLatch(1), openedSecond = new CountDownLatch(1);
        AtomicReference<GameSpaceRestartProbe.Result> second = new AtomicReference<>();
        AtomicInteger firstCount = new AtomicInteger();
        try {
            GameSpaceRestartProbe.start("test.game", 10123, main, (command, lines, end) -> {
                lines.b("57");
                lines.b(MARKER + "0:ps");
                return new ShellProcessHandle() {
                    public boolean alive() { return true; }
                    public void close() {
                        closing.countDown();
                        try { release.await(); } catch (InterruptedException ignored) {}
                    }
                };
            }, worker, 8_000L, result -> {
                assertEquals(GameSpaceRestartProbe.Result.RUNNING, result);
                firstCount.incrementAndGet();
            });
            assertTrue(closing.await(2, TimeUnit.SECONDS));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1, firstCount.get());
            GameSpaceRestartProbe.start("other.game", 10124, main, (command, lines, end) -> {
                lines.b(MARKER + "1:activity");
                return new ShellProcessHandle() {
                    public boolean alive() { return true; }
                    public void close() { openedSecond.countDown(); }
                };
            }, worker, 8_000L, second::set);
            assertTrue("second probe was blocked behind first close", openedSecond.await(2, TimeUnit.SECONDS));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(GameSpaceRestartProbe.Result.STOPPED, second.get());
            assertEquals(1, firstCount.get());
        } finally {
            release.countDown();
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS));
        }
    }

    @Test public void readOnlyOverlayProofDoesNotReconcilePendingRestartJournal() {
        android.content.Context context = org.robolectric.RuntimeEnvironment.getApplication();
        android.content.SharedPreferences preferences = context.getSharedPreferences("guarly_pending_restart", 0);
        String missingPackage = "uninstalled.test.game";
        String record = "DISPATCH:0123456789abcdef0123456789abcdef:42";
        assertTrue(preferences.edit().putString(missingPackage, record).commit());
        try {
            // Missing package ensures there is no transport access in this fixture.
            assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, GameSpaceRestartProbe.queryAuthorized(
                    context, missingPackage, 100L, ignored -> fail("unexpected positive proof"), false));
            assertEquals(record, preferences.getString(missingPackage, null));
        } finally {
            preferences.edit().remove(missingPackage).commit();
        }
    }

    @Test public void argv0ColumnPreservesUidAndExactPackageChecksWithOldPsFallback() {
        String command = GameSpaceRestartProbe.command("com.dts.freefireth", 10123, true);
        assertTrue(command.contains("PID=,UID=,NAME=,ARGS="));
        assertTrue(command.contains("PID=,UID=,NAME= 2>/dev/null"));
        assertTrue(command.contains("[ \"$u\" = '10123' ] || continue;"));
        assertTrue(command.contains("case \"$arg0\" in 'com.dts.freefireth'|'com.dts.freefireth':*"));
        assertFalse(GameSpaceRestartProbe.command("com.dts.freefireth", 10123, false).contains("ARGS="));
    }

    @Test public void busyWorkerDoesNotQueueAnotherShellQuery() {
        Handler main = new Handler(Looper.getMainLooper());
        AtomicReference<GameSpaceRestartProbe.Result> delivered = new AtomicReference<>();
        GameSpaceRestartProbe.start("test.game", 10123, main,
                (c, l, e) -> { fail("Rejected worker reached shell"); return null; },
                task -> { throw new java.util.concurrent.RejectedExecutionException(); },
                100L, delivered::set);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(GameSpaceRestartProbe.Result.UNKNOWN, delivered.get());
    }
}

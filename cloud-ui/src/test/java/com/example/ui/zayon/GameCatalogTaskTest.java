package com.example.ui.zayon;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class GameCatalogTaskTest {
    @Test public void firstFailureReleasesEveryWaiterAndExplicitRetryLoadsObservedCatalog() {
        GameCatalogTask.LoadCycle cycle = new GameCatalogTask.LoadCycle();
        AtomicInteger successes = new AtomicInteger(), failures = new AtomicInteger();
        assertTrue(cycle.join(successes::incrementAndGet, failures::incrementAndGet));
        assertFalse(cycle.join(successes::incrementAndGet, failures::incrementAndGet));
        GameCatalogTask.<List<String>>load(() -> { throw new IllegalStateException("cold resource failure"); },
                value -> fail("Failure cannot become empty success"),
                error -> cycle.finish(false, callback -> fail("unexpected callback failure")));
        assertEquals(0, successes.get());
        assertEquals(2, failures.get());
        assertTrue(cycle.join(successes::incrementAndGet, failures::incrementAndGet));
        GameCatalogTask.load(() -> List.of("observed.game"), values -> {
            assertEquals(List.of("observed.game"), values);
            cycle.finish(true, callback -> fail("unexpected callback failure"));
        }, error -> fail("retry unexpectedly failed"));
        assertEquals(1, successes.get());
        assertEquals(2, failures.get());
        assertTrue(cycle.join(successes::incrementAndGet, failures::incrementAndGet));
        GameCatalogTask.load(List::<String>of, values -> {
            assertTrue(values.isEmpty()); // a truly observed empty list is success.
            cycle.finish(true, callback -> fail("unexpected callback failure"));
        }, error -> fail("empty observation unexpectedly failed"));
        assertEquals(2, successes.get());
    }

    @Test public void linkErrorAndFailedCallbackCannotStrandOtherWaiters() {
        GameCatalogTask.LoadCycle cycle = new GameCatalogTask.LoadCycle();
        AtomicInteger notified = new AtomicInteger(), callbackErrors = new AtomicInteger();
        cycle.join(() -> fail("unexpected success"), () -> { throw new IllegalStateException("removed owner"); });
        cycle.join(() -> fail("unexpected success"), notified::incrementAndGet);
        GameCatalogTask.<List<String>>load(() -> { throw new NoClassDefFoundError("resource"); },
                value -> fail("unexpected success"),
                error -> cycle.finish(false, callback -> callbackErrors.incrementAndGet()));
        assertEquals(1, callbackErrors.get());
        assertEquals(1, notified.get());
        assertTrue(cycle.join(notified::incrementAndGet, () -> fail("unexpected failure")));
        cycle.finish(true, callback -> fail("unexpected callback failure"));
        assertEquals(2, notified.get());
    }
}

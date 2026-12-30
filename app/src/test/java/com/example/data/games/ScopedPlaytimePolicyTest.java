package com.example.data.games;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScopedPlaytimePolicyTest {
    @Test public void onlyCreditsObservedTime() {
        assertEquals(2000L, ScopedPlaytimePolicy.credit(2000, 2000, -1));
        assertEquals(750L, ScopedPlaytimePolicy.credit(2000, 2000, 750));
        assertEquals(0L, ScopedPlaytimePolicy.credit(2000, 2000, 0));
        assertEquals(2000L, ScopedPlaytimePolicy.credit(2000, 2000, 2500));
    }
    @Test public void rejectsClockChangesAndLongGaps() {
        assertEquals(0L, ScopedPlaytimePolicy.credit(10000, 10000, -1));
        assertEquals(0L, ScopedPlaytimePolicy.credit(2000, -100, -1));
        assertEquals(0L, ScopedPlaytimePolicy.credit(2000, 4000, -1));
        assertEquals(0L, ScopedPlaytimePolicy.credit(0, 0, -1));
    }
}

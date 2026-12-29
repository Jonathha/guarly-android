package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayCloseActionTest {
    @Test public void delayedCallbackOnlyClosesItsOwnWindow() {
        Object first = new Object(), second = new Object();
        Object[] current = {first};
        int[] closed = {0};
        Runnable firstClose=OverlayCloseAction.forOwner(() -> current[0]==first, () -> {
            current[0]=null; closed[0]++;
        });
        Runnable secondClose=OverlayCloseAction.forOwner(() -> current[0]==second, () -> {
            current[0]=null; closed[0]++;
        });
        // Window replaced before its delayed animation finishes.
        current[0]=second;
        firstClose.run();
        assertSame(second,current[0]);
        assertEquals(0,closed[0]);
        secondClose.run();
        assertNull(current[0]);
        secondClose.run();
        assertEquals(1,closed[0]);
    }

    @Test public void failedSaveUnlocksWithoutClosingAndLeavesDraftAvailable() {
        int[] calls={0,0,0};
        OverlayCloseAction.finishSave(false,true,()->{calls[0]++;return true;},
                ()->calls[1]++,()->calls[2]++);
        assertEquals(0,calls[0]); assertEquals(0,calls[1]); assertEquals(1,calls[2]);
    }

    @Test public void successfulPersistenceSchedulesCloseEvenIfRefreshFailed() {
        int[] calls={0,0,0};
        // The editor invokes finishSave in finally, independently of refresh success.
        OverlayCloseAction.finishSave(true,true,()->{calls[0]++;return true;},
                ()->calls[1]++,()->calls[2]++);
        assertEquals(1,calls[0]); assertEquals(0,calls[1]); assertEquals(0,calls[2]);
    }

    @Test public void rejectedOrDetachedCloseScheduleClosesImmediately() {
        int[] calls={0,0,0};
        OverlayCloseAction.finishSave(true,true,()->{calls[0]++;return false;},
                ()->calls[1]++,()->calls[2]++);
        assertEquals(1,calls[0]); assertEquals(1,calls[1]); assertEquals(0,calls[2]);
        OverlayCloseAction.finishSave(true,false,()->{calls[0]++;return true;},
                ()->calls[1]++,()->calls[2]++);
        assertEquals(1,calls[0]); assertEquals(2,calls[1]); assertEquals(0,calls[2]);
    }
}

package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class RamCleanResultTest {
    @Test public void dispatchAndPositiveObservedDeltaAreRequired() {
        long[] before = {4000,1000}, after = {4000,1400};
        RamCleanResult actual=uc1.result(before,after,true);
        assertTrue(actual.a);assertEquals(75,actual.b);assertEquals(65,actual.c);
        assertEquals(409600L,actual.d);
        assertFalse(uc1.result(before,after,false).a);
        assertFalse(uc1.result(before,before,true).a);
        assertFalse(uc1.result(before,new long[]{4000,600},true).a);
    }
    @Test public void inaccessibleAndInconsistentSamplesNeverInventGain() {
        assertFalse(uc1.validSample(new long[]{4000,-1}));
        assertFalse(uc1.validSample(new long[]{0,0}));
        assertFalse(uc1.validSample(new long[]{4000,4001}));
        assertTrue(uc1.validSample(new long[]{4000,0}));
        assertFalse(uc1.result(new long[]{4000,1000},new long[]{4001,1400},true).a);
        assertFalse(uc1.result(new long[]{4000,-1},new long[]{4000,600},true).a);
    }
}

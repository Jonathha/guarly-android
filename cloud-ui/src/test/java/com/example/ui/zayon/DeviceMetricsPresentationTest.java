package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DeviceMetricsPresentationTest {
    @Test public void frequencyRatioUsesFloatingPointAndDoesNotInventUnknownMaximum() {
        assertEquals(0.6f,gq.frequencyFraction(1_200_000,2_000_000),0.00001f);
        assertEquals(1f,gq.frequencyFraction(2_200_000,2_000_000),0f);
        assertTrue(Float.isNaN(gq.frequencyFraction(1_200_000,-1)));
        assertTrue(Float.isNaN(gq.frequencyFraction(0,2_000_000)));
    }
    @Test public void hudDistinguishesAbsentFromMeasuredZero() {
        assertEquals("–",OverlayHudFrameView.meterLabel(-1));
        assertEquals("0%",OverlayHudFrameView.meterLabel(0));
        assertEquals("60%",OverlayHudFrameView.meterLabel(60));
    }
}

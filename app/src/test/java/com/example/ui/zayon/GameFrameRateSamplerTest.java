package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameFrameRateSamplerTest {
    private static final String GAME = "com.dts.freefireth";
    private static final String SURFACE = "SurfaceView[" + GAME + "/.GameActivity](BLAST)#12";

    @Test public void findsExactGameSurfaceAmongAndroid15Layers() {
        String raw = "RequestedLayerState{" + GAME + "/.GameActivity#4 z=1}\n"
                + "RequestedLayerState{" + SURFACE + " parentId=4 relativeParentId=5}\n"
                + "RequestedLayerState{" + SURFACE + " parentId=4}\n"
                + "RequestedLayerState{SurfaceView[" + GAME + "x/.Other](BLAST)#8 parentId=2}\n"
                + "RequestedLayerState{SurfaceView[" + GAME + "/.Old](BLAST)#9 !handle}\n"
                + "Background for " + SURFACE + "\n"
                + "Splash Screen " + GAME + "\n";
        java.util.ArrayList<String> result = mx.candidateLayers(raw, GAME);
        assertEquals(2, result.size());
        assertEquals(SURFACE, result.get(0));
        assertEquals(GAME + "/.GameActivity#4", result.get(1));
        assertFalse(mx.belongsToGame("SurfaceView[" + GAME + ".clone/.Game]", GAME));
        assertFalse(mx.belongsToGame("SurfaceView[other." + GAME + "/.Game]", GAME));
    }

    @Test public void onlyActualPresentationTimeIsUsedAndDuplicatesAreRemoved() {
        String raw = "16666666\n"
                + "100 400000000 110\n"
                + "300 100000000 310\n"
                + "100 400000000 110\n"
                + "200 9223372036854775807 220\n"
                + "0 500000000 0\n"
                + "100 0 110\n"
                + "malformed 999 999\n";
        assertArrayEquals(new long[] {100000000, 400000000}, mx.actualPresentTimes(raw));
        assertEquals(3, mx.measure(mx.actualPresentTimes(raw), 450000000));
    }

    @Test public void measuresRecentSixtyFramesInsteadOfRefreshHeader() {
        StringBuilder raw = new StringBuilder("8333333\n"); // 120 Hz screen
        long first = 9_000_000_000L;
        for (int i = 0; i <= 60; i++) {
            long actual = first + Math.round(i * (1_000_000_000.0 / 60.0));
            raw.append(actual - 1000).append(' ').append(actual).append(' ').append(actual - 500).append('\n');
        }
        assertEquals(60, mx.measure(mx.actualPresentTimes(raw.toString()), 10_010_000_000L));
    }

    @Test public void noSampleForDisplayPeriodOnlyPermissionDenialOrStaleFrames() {
        assertEquals(-1, mx.measure(mx.actualPresentTimes("16666666\n"), 3_000_000_000L));
        assertEquals(-1, mx.measure(mx.actualPresentTimes("Permission Denial\n"), 3_000_000_000L));
        assertEquals(-1, mx.measure(new long[]{1_000_000_000L, 1_250_000_000L}, 3_000_000_000L));
        assertEquals(-1, mx.measure(new long[]{3_000_000_000L, 3_250_000_000L}, 3_000_000_000L));
        assertEquals(-1, mx.measure(new long[]{1_000_000_000L, 1_000_000_001L}, 1_100_000_000L));
    }

    @Test public void discoveryRetriesDuringGameLoadingThenBacksOff() {
        assertEquals(1200L, mx.missingLayerRetryMs(1));
        assertEquals(2400L, mx.missingLayerRetryMs(2));
        assertEquals(4800L, mx.missingLayerRetryMs(3));
        assertEquals(10000L, mx.missingLayerRetryMs(4));
        assertEquals(10000L, mx.missingLayerRetryMs(100));
    }

    @Test public void shellLayerArgumentEscapesQuotes() {
        assertEquals("'normal layer'", mx.quoteLayer("normal layer"));
        assertEquals("'a'\\''b'", mx.quoteLayer("a'b"));
    }
}

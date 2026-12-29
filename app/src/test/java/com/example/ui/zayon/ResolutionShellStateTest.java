package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class ResolutionShellStateTest {
    private static ResolutionShellState parse(String extra) {
        return ResolutionShellState.parse("Physical size: 720x1600\nPhysical density: 320\n" + extra);
    }

    @Test public void noOverrideResetsBothFields() {
        ResolutionShellState state = parse("");
        assertNotNull(state);
        assertEquals("wm size reset && wm density reset", state.command());
        assertFalse(state.sizeOverride);
        assertFalse(state.densityOverride);
    }

    @Test public void independentOverridesRestoreExactly() {
        ResolutionShellState size = parse("Override size: 900x1800\n");
        assertNotNull(size);
        assertEquals("wm size 900x1800 && wm density reset", size.command());
        ResolutionShellState dpi = parse("Override density: 410\n");
        assertEquals("wm size reset && wm density 410", dpi.command());
        ResolutionShellState both = parse("Override size: 900x1800\nOverride density: 410\n");
        assertEquals("wm size 900x1800 && wm density 410", both.command());
        assertTrue(both.restoreCommand().contains("; rs=$?; wm density 410; rd=$?;"));
        assertTrue(both.matches(ResolutionShellState.decode(both.encode())));
    }

    @Test public void orderedRequestAndClampingDiffer() {
        ResolutionShellState target = parse("").target(1600, 720, 450);
        assertEquals("wm size 1600x720 && wm density 450", target.command());
        assertFalse(parse("Override size: 720x1600\nOverride density: 450\n").matches(target));
        assertFalse(parse("Override size: 1440x720\nOverride density: 450\n").matches(target));
        assertTrue(parse("Override size: 1600x720\nOverride density: 450\n").matches(target));
    }

    @Test public void equalToPhysicalNormalizesToNoObservableOverride() {
        ResolutionShellState state = parse("Override size: 720x1600\nOverride density: 320\n");
        assertFalse(state.sizeOverride);
        assertFalse(state.densityOverride);
        assertTrue(state.matches(parse("")));
    }

    @Test public void incompleteAndAmbiguousReadbacksNeverPass() {
        assertNull(ResolutionShellState.parse("Physical size: 720x1600\n"));
        assertNull(parse("Override size: 0x1600\n"));
        assertNull(parse("Physical density: 410\n"));
        assertNull(parse("Override density: 410\nOverride density: 400\n"));
        assertNull(parse("Error: permission denied\n"));
        assertNull(parse("Override size: 999999999999x1600\n"));
        assertNull(ResolutionShellState.decode("720,1600,320,720,0,320"));
    }

    @Test public void physicalDisplayChangeIsNotTheSameTarget() {
        ResolutionShellState before = parse("Override size: 900x1800\n");
        ResolutionShellState different = ResolutionShellState.parse(
                "Physical size: 1080x2400\nOverride size: 900x1800\nPhysical density: 320\n");
        assertNotNull(different);
        assertFalse(before.samePhysical(different));
        assertFalse(before.matches(different));
    }

    @Test public void whitespaceAndCrLfAccepted() {
        ResolutionShellState state = ResolutionShellState.parse(
                " Physical size:\t720x1600 \r\n Override size:900x1800\r\nPhysical density: 320\r\n");
        assertNotNull(state);
        assertEquals(900, state.width);
        assertTrue(state.guardMatch().contains("sed"));
    }
}

package com.example.ui.zayon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerPanelSizingTest {
    @Test fun normalCompactFitsTwoRowsAndLeavesRoomToExpand() {
        val viewport = 776f
        val compact = PickerPanelSizing.compact(viewport, false, 2, 1f, 0)
        assertTrue(compact in 450f..520f)
        assertTrue(compact < PickerPanelSizing.maximum(viewport))
    }

    @Test fun filtersAndFootersReceiveAdditionalSpace() {
        val viewport = 776f
        val normal = PickerPanelSizing.compact(viewport, false, 2, 1f, 0)
        val editing = PickerPanelSizing.compact(viewport, true, 2, 1f, 1)
        assertTrue(editing > normal)
        assertTrue(editing <= PickerPanelSizing.maximum(viewport))
        assertTrue(PickerPanelSizing.compact(viewport, true, 50, 1.2f, 2) <= PickerPanelSizing.maximum(viewport))
    }

    @Test fun keyboardOrLandscapeRestoreOriginalViewportBounds() {
        for (height in listOf(0f, 240f, 370f, 539f)) {
            assertEquals(PickerPanelSizing.maximum(height), PickerPanelSizing.compact(height, true, 10, 1.2f, 2), .001f)
        }
    }

    @Test fun gestureSettlesOrDismissesOnlyOnTheExpectedStage() {
        assertEquals(1, PickerPanelSizing.destination(false, -80f, 0f, false))
        assertEquals(0, PickerPanelSizing.destination(true, 80f, 0f, false))
        assertEquals(-1, PickerPanelSizing.destination(false, 80f, 0f, false))
        assertEquals(0, PickerPanelSizing.destination(false, 30f, 0f, false))
        assertEquals(1, PickerPanelSizing.destination(true, -80f, 0f, true))
        assertEquals(0, PickerPanelSizing.destination(false, 120f, 2000f, true))
        assertEquals(1, PickerPanelSizing.destination(false, -15f, -1200f, false))
    }
}

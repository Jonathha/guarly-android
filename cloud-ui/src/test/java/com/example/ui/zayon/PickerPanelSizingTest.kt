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

    @Test fun smallPhoneLibraryWithFooterLeavesRoomForTwoCompleteRows() {
        val height = PickerPanelSizing.compact(640f, true, 10, 1f, 1)
        val usable = height - 24f // simulated navigation bar
        val header = PickerPanelSizing.headerLimit(usable, true, 10, 1f, 1)
        val list = usable - header - 12f - 56f
        assertTrue(list >= 2 * PickerPanelSizing.rowHeight(1f))
    }

    @Test fun ordinaryPhoneLibraryWithFooterLeavesRoomForThreeCompleteRows() {
        val height = PickerPanelSizing.compact(776f, true, 10, 1f, 1)
        val usable = height - 24f
        val header = PickerPanelSizing.headerLimit(usable, true, 10, 1f, 1)
        assertTrue(usable - header - 12f - 56f >= 3 * PickerPanelSizing.rowHeight(1f))
    }

    @Test fun keyboardDoesNotGiveAlmostAllAvailableHeightToTheHeader() {
        val height = PickerPanelSizing.compact(360f, true, 10, 1f, 1)
        val usable = height - 24f
        val header = PickerPanelSizing.headerLimit(usable, true, 10, 1f, 1)
        assertTrue(header >= 96f)
        assertTrue(usable - header - 12f - 56f >= PickerPanelSizing.rowHeight(1f))
    }

    @Test fun compactHeightAndIncreasedTextStillPreferTwoRowsWhenHeaderCanScroll() {
        for ((viewport, scale) in listOf(540f to 1f, 640f to 1.3f)) {
            val usable = PickerPanelSizing.compact(viewport, true, 10, scale, 1) - 24f
            val header = PickerPanelSizing.headerLimit(usable, true, 10, scale, 1)
            val estimatedFooter = 56f + 20f * (scale - 1f)
            assertTrue(usable - header - 12f - estimatedFooter >= 2 * PickerPanelSizing.rowHeight(scale) - .01f)
        }
    }

    @Test fun largerFontAndMultipleFootersStayWithinMeasuredContentBounds() {
        for (viewport in listOf(0f, 240f, 320f, 360f, 540f, 640f, 776f, 850f, 1024f)) {
            for (editing in listOf(false, true)) {
                for (count in listOf(0, 1, 3, 10)) {
                    for (scale in listOf(1f, 1.3f, 1.6f)) {
                        for (footers in 0..2) {
                            val size = PickerPanelSizing.compact(viewport, editing, count, scale, footers)
                            assertTrue(size >= 0f && size <= viewport)
                            val usable = (size - 24f).coerceAtLeast(0f)
                            val header = PickerPanelSizing.headerLimit(usable, editing, count, scale, footers)
                            assertTrue(header >= 0f && header <= usable)
                        }
                    }
                }
            }
        }
    }

    @Test fun changingViewportDoesNotAbruptlyShrinkTheSheet() {
        for (editing in listOf(false, true)) for (count in listOf(0, 1, 10)) {
            var previous = 0f
            for (height in 240..1024) {
                val current = PickerPanelSizing.compact(height.toFloat(), editing, count, 1f, 1)
                assertTrue(current >= previous - .01f)
                previous = current
            }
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

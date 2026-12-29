package com.example.cloud

import android.graphics.Rect
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.*

internal object CloudRenderChecks {
    fun centeredCard(title: String, bounds: Rect, safeArea: Rect, density: Float) {
        // Allow minor platform differences in system-bar bounds,
        // but never a return to a bottom-aligned full-width sheet.
        val tolerance = 20f * density
        assertTrue("Settings not centered horizontally: $bounds / $safeArea",
            kotlin.math.abs(bounds.exactCenterX() - safeArea.exactCenterX()) <= tolerance)
        assertTrue("Settings not centered vertically: $bounds / $safeArea",
            kotlin.math.abs(bounds.exactCenterY() - safeArea.exactCenterY()) <= tolerance)
        assertTrue("Settings card must keep side margins",
            bounds.left > safeArea.left && bounds.right < safeArea.right)
        assertTrue("Settings card exceeds max width", bounds.width() <= 560f * density + 1f)
        assertTrue("Settings card exceeds safe viewport",
            bounds.top >= safeArea.top && bounds.bottom <= safeArea.bottom)
        Log.i("GuarlyCloudProof", "Centered settings card $title: $bounds within $safeArea")
    }

    fun launchField(slot: ViewGroup, text: String) {
        assertEquals(View.VISIBLE, slot.visibility)
        assertEquals(2, slot.childCount)
        assertEquals(View.GONE, slot.getChildAt(0).visibility)
        val label = slot.getChildAt(1) as TextView
        assertEquals(View.VISIBLE, label.visibility)
        assertEquals(text, label.text.toString())
        assertEquals(0xff14232d.toInt(), label.currentTextColor)
        val background = label.background as android.graphics.drawable.GradientDrawable
        assertEquals(0xffe0edf2.toInt(), background.color?.defaultColor)
        assertEquals(10f * label.resources.displayMetrics.density, background.cornerRadius, 0.5f)
        val expectedTextPx = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, 12f, label.resources.displayMetrics)
        assertEquals(expectedTextPx, label.textSize, 0.5f)
        assertFalse(label.includeFontPadding)
        assertTrue(label.compoundDrawables.all { it == null })
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, label.accessibilityLiveRegion)
        val params = slot.layoutParams as android.widget.FrameLayout.LayoutParams
        assertEquals(android.view.Gravity.BOTTOM, params.gravity and android.view.Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(android.view.Gravity.CENTER_HORIZONTAL, params.gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK)
    }
}

package com.example.ui.zayon

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Sizing in logical dp; preserve a compact sheet without sacrificing its game list. */
internal object PickerPanelSizing {
    private const val LIST_TOP = 12f
    private const val NAVIGATION_ALLOWANCE = 48f

    fun maximum(viewport: Float): Float {
        // Reduce the top gap continuously when IME/landscape shrinks the
        // available area; avoid a jump at a fixed screen-height threshold.
        val topGap = minOf(112f, (viewport - 320f).coerceAtLeast(0f) * .18f)
        return (viewport - topGap).coerceAtLeast(0f)
    }

    private fun extraScale(fontScale: Float) = (fontScale - 1f).coerceAtLeast(0f)

    private fun estimatedHeader(editing: Boolean, fontScale: Float): Float =
        (if (editing) 304f else 266f) + 42f * extraScale(fontScale)

    fun rowHeight(fontScale: Float): Float = 76f + 30f * extraScale(fontScale)

    private fun expectedRows(count: Int, fontScale: Float): Float =
        if (count <= 0) 104f else minOf(count, 3) * rowHeight(fontScale)

    private fun footers(footerCount: Int, fontScale: Float): Float =
        footerCount.coerceAtLeast(0) * (56f + 20f * extraScale(fontScale))

    fun compact(viewport: Float, editing: Boolean, count: Int, fontScale: Float, footerCount: Int): Float {
        val max = maximum(viewport)
        // Prefer room for up to three actual rows; the former 66% cap
        // defeated the calculated requirement on smaller phones.
        val needed = estimatedHeader(editing, fontScale) + expectedRows(count, fontScale) +
            LIST_TOP + NAVIGATION_ALLOWANCE + footers(footerCount, fontScale)
        return minOf(max, maxOf(needed, viewport * .50f))
    }

    /** Content height is measured after navigation insets have been consumed.
     * On cramped displays the existing scrollable header yields space for the
     * list, while retaining a reachable header even with the keyboard open. */
    fun headerLimit(contentHeight: Float, editing: Boolean, count: Int,
                    fontScale: Float, footerCount: Int): Float {
        val available = (contentHeight - LIST_TOP - footers(footerCount, fontScale)).coerceAtLeast(0f)
        val header = estimatedHeader(editing, fontScale)
        val desiredList = expectedRows(count, fontScale)
        val minHeader = minOf(96f, available * .45f)
        val row = rowHeight(fontScale)
        // Prefer two full rows when at least three quarters of the heading
        // can remain visible; below that, keep one row and reachable filters.
        val minimumRows = if (count >= 2 && available >= header * .75f + 2 * row) 2 * row else row
        val wantedList = maxOf(minOf(minimumRows, desiredList), available - header)
        val reserve = minOf(desiredList, wantedList, (available - minHeader).coerceAtLeast(0f))
        return (available - reserve).coerceAtLeast(0f)
    }

    fun destination(expanded: Boolean, distance: Float, velocity: Float, cancelled: Boolean): Int {
        if (cancelled) return if (expanded) 1 else 0
        val up = distance < -60f || distance < 0f && velocity < -900f
        val down = distance > 60f || distance > 0f && velocity > 900f
        return when {
            up -> 1
            down && expanded -> 0
            down -> -1
            expanded -> 1
            else -> 0
        }
    }
}

internal class PickerPanelDrag {
    var expanded by mutableStateOf(false)
        private set
    var heightOverride by mutableStateOf<Dp?>(null)
        private set
    var offset by mutableStateOf(0.dp)
        private set
    private var startHeight: Dp? = null

    fun begin(height: Dp) {
        startHeight = height
        heightOverride = height
    }

    fun move(delta: Dp, compact: Dp, maximum: Dp) {
        val start = startHeight ?: return
        val desired = start - delta
        heightOverride = desired.coerceIn(compact, maximum)
        offset = (compact - desired).coerceAtLeast(0.dp) * .85f
    }

    fun end(distance: Float, velocity: Float, cancelled: Boolean): Boolean {
        if (startHeight == null) return false
        val destination = PickerPanelSizing.destination(expanded, distance, velocity, cancelled)
        startHeight = null
        heightOverride = null
        if (destination < 0) return true
        offset = 0.dp
        expanded = destination == 1
        return false
    }
}

internal class PickerPanelMotion(
    val height: Dp,
    val offset: Dp,
    val begin: () -> Unit,
    val move: (Float) -> Unit,
    val end: (Float, Float, Boolean) -> Unit
)

@Composable
internal fun rememberPickerPanelMotion(
    viewport: Dp, editing: Boolean, count: Int, footerCount: Int,
    closing: Boolean, dismiss: () -> Unit
): PickerPanelMotion {
    val density = LocalDensity.current
    val maximum = PickerPanelSizing.maximum(viewport.value).dp
    val compact = PickerPanelSizing.compact(viewport.value, editing, count, density.fontScale, footerCount).dp
    val drag = remember { PickerPanelDrag() }
    val curve = CubicBezierEasing(.2f, 0f, 0f, 1f)
    val dragging = drag.heightOverride != null
    val target = drag.heightOverride?.coerceIn(compact, maximum)
        ?: if (drag.expanded) maximum else compact
    val height by animateDpAsState(target, if (dragging) snap() else tween(240, easing = curve), label = "pickerHeight")
    val offset by animateDpAsState(drag.offset, if (dragging) snap() else tween(240, easing = curve), label = "pickerOffset")
    return PickerPanelMotion(height.coerceIn(0.dp, maximum), offset,
        begin = { if (!closing) drag.begin(height) },
        move = { if (!closing) drag.move(with(density) { it.toDp() }, compact, maximum) },
        end = { distance, velocity, cancelled ->
            if (!closing && drag.end(distance / density.density, velocity / density.density, cancelled)) dismiss()
        })
}

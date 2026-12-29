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

/** Pure sizing rules. Smaller viewports (IME, landscape) keep the original full-height policy. */
internal object PickerPanelSizing {
    fun maximum(viewport: Float): Float =
        (viewport - minOf(152f, viewport * (152f / 852f))).coerceAtLeast(0f)

    fun compact(viewport: Float, editing: Boolean, count: Int, fontScale: Float, footerCount: Int): Float {
        val max = maximum(viewport)
        if (viewport < 540f) return max
        // Real island_top.xml: orb, title, search and one/two 38dp filters.
        val header = (if (editing) 286f else 248f) + 42f * (fontScale - 1f).coerceAtLeast(0f)
        // Real item_island_app.xml: 46dp art + 22dp padding + 8dp row spacing.
        val rows = if (count == 0) 104f else minOf(count, 3) * (76f + 30f * (fontScale - 1f).coerceAtLeast(0f))
        val needed = header + rows + 52f + 24f + footerCount * 48f
        return minOf(max, maxOf(needed, viewport * .50f).coerceAtMost(viewport * .66f + footerCount * 48f))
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

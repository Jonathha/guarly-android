package com.example.ui.zayon

import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.Space
import com.example.guarly.cloud.resources.R
import kotlin.math.roundToInt

/** Keep the visual pills intact while extending their vertical hit areas within free parent space. */
internal object HomeTouchTargets {
    fun install(root: View) {
        val empty = root.findViewById<View>(R.id.home_add_game)
        (empty?.parent as? FrameLayout)?.let { wrapper ->
            wrapper.minimumHeight = (48f * wrapper.resources.displayMetrics.density).roundToInt()
            (empty.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                params.gravity = Gravity.CENTER
                empty.layoutParams = params
            }
        }
        listOf(R.id.home_add_pill, R.id.home_add_game, R.id.hero_main).forEach { id ->
            val target = root.findViewById<View>(id) ?: return@forEach
            val parent = target.parent as? ViewGroup ?: return@forEach
            TargetBinding(root, parent, target).install()
        }
    }

    private class TargetBinding(
        private val root: View,
        private val parent: ViewGroup,
        private val target: View
    ) : View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private var observer: ViewTreeObserver? = null
        private var owned: TouchDelegate? = null
        private var currentBounds: Rect? = null

        fun install() {
            root.addOnAttachStateChangeListener(this)
            if (root.isAttachedToWindow) onViewAttachedToWindow(root)
        }

        override fun onViewAttachedToWindow(v: View) {
            observer = v.viewTreeObserver.also { it.addOnGlobalLayoutListener(this) }
            onGlobalLayout()
        }

        override fun onViewDetachedFromWindow(v: View) {
            observer?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
            observer = null
            clear()
        }

        private fun clear() {
            if (owned != null && parent.touchDelegate === owned) parent.touchDelegate = null
            owned = null
            currentBounds = null
        }

        override fun onGlobalLayout() {
            if (!target.isShown || !target.isEnabled || !target.isClickable ||
                target.width == 0 || target.height == 0 || parent.isClickable || parent.isLongClickable) {
                clear()
                return
            }
            // A delegate installed by another component belongs to that component.
            if (parent.touchDelegate != null && parent.touchDelegate !== owned) return
            val visual = Rect()
            target.getHitRect(visual)
            val minimum = (48f * target.resources.displayMetrics.density).roundToInt()
            if (visual.height() >= minimum) {
                clear()
                return
            }
            var above = 0
            var below = parent.height
            val siblingBounds = Rect()
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                if (child === target || child is Space || child.visibility != View.VISIBLE) continue
                child.getHitRect(siblingBounds)
                if (siblingBounds.right <= visual.left || siblingBounds.left >= visual.right) continue
                if (siblingBounds.bottom <= visual.top) above = maxOf(above, siblingBounds.bottom)
                else if (siblingBounds.top >= visual.bottom) below = minOf(below, siblingBounds.top)
                else {
                    // Another visible element intersects this column; preserve its existing hit region.
                    clear()
                    return
                }
            }
            val missing = (minimum - visual.height()).coerceAtLeast(0)
            var top = (visual.top - missing / 2).coerceAtLeast(above)
            val bottom = (top + minimum).coerceAtMost(below)
            top = (bottom - minimum).coerceAtLeast(above)
            val bounds = Rect(visual.left, minOf(top, visual.top), visual.right, maxOf(bottom, visual.bottom))
            if (bounds == visual) {
                clear()
                return
            }
            if (bounds == currentBounds && parent.touchDelegate === owned) return
            val delegate = VisibleTargetDelegate(bounds, target)
            parent.touchDelegate = delegate
            owned = delegate
            currentBounds = bounds
        }
    }

    private class VisibleTargetDelegate(bounds: Rect, private val target: View) : TouchDelegate(bounds, target) {
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!target.isShown || !target.isEnabled || !target.isClickable) {
                if (event.actionMasked != MotionEvent.ACTION_DOWN) {
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                }
                return false
            }
            return super.onTouchEvent(event)
        }
    }
}

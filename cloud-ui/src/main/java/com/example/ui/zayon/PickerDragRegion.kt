package com.example.ui.zayon

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.example.guarly.cloud.resources.R
import kotlin.math.abs

/** The handle and noninteractive heading drag; search, close, filters and list keep native input. */
internal class PickerDragRegion(context: Context) : FrameLayout(context) {
    var motion: PickerPanelMotion? = null
    var closing = false
    var headingScrolls = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val bounds = Rect()
    private val rootLocation = IntArray(2)
    private var capturing = false
    private var dragging = false
    private var pointer = -1
    private var downX = 0f
    private var downY = 0f
    private var tracker: VelocityTracker? = null

    private fun contains(view: View, x: Int, y: Int): Boolean =
        view.getGlobalVisibleRect(bounds) && bounds.contains(x, y)

    private fun isHeading(event: MotionEvent): Boolean {
        rootView.getLocationOnScreen(rootLocation)
        val x = event.rawX.toInt() - rootLocation[0]
        val y = event.rawY.toInt() - rootLocation[1]
        val close = findViewById<View>(R.id.island_close)
        val header = findViewById<View>(R.id.island_header)
        if (contains(close, x, y)) return false
        if (headingScrolls) {
            val handle = findViewById<View>(R.id.island_handle)
            if (!handle.getGlobalVisibleRect(bounds)) return false
            val handleBottom = bounds.bottom + (12 * resources.displayMetrics.density).toInt()
            return getGlobalVisibleRect(bounds) && bounds.contains(x, y) && y < handleBottom
        }
        if (!header.getGlobalVisibleRect(bounds)) return false
        val bottom = bounds.bottom
        if (!getGlobalVisibleRect(bounds)) return false
        return bounds.contains(x, y) && y < bottom
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (closing) {
            finish(true)
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            finish(true)
            capturing = isHeading(event)
            if (!capturing) return super.dispatchTouchEvent(event)
            pointer = event.getPointerId(0)
            downX = event.rawX
            downY = event.rawY
            tracker = VelocityTracker.obtain()
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        if (!capturing) return super.dispatchTouchEvent(event)
        feed(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (pointer != event.getPointerId(0)) {
                    finish(true, keepCapture = true)
                } else {
                    val dy = event.rawY - downY
                    if (!dragging && abs(dy) > slop && abs(dy) > abs(event.rawX - downX)) {
                        motion?.begin?.invoke()
                        dragging = true
                    }
                    if (dragging) motion?.move?.invoke(dy)
                }
            }
            MotionEvent.ACTION_UP -> finish(false, event.rawY - downY)
            MotionEvent.ACTION_CANCEL -> finish(true)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> finish(true, keepCapture = true)
        }
        return true
    }

    private fun feed(event: MotionEvent) {
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation(event.rawX - event.x, event.rawY - event.y)
        tracker?.addMovement(copy)
        copy.recycle()
    }

    private fun finish(cancelled: Boolean, distance: Float = 0f, keepCapture: Boolean = false) {
        if (dragging) {
            tracker?.computeCurrentVelocity(1000)
            motion?.end?.invoke(distance, tracker?.yVelocity ?: 0f, cancelled)
        }
        tracker?.recycle()
        tracker = null
        pointer = -1
        dragging = false
        capturing = keepCapture
        if (!keepCapture) parent?.requestDisallowInterceptTouchEvent(false)
    }

    override fun onDetachedFromWindow() {
        finish(true)
        super.onDetachedFromWindow()
    }
}

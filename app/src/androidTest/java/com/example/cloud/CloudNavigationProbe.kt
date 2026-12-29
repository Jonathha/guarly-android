package com.example.cloud

import android.app.UiAutomation
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Assert.assertTrue

/** Accessibility input and discovery shared by the navigation render scenario. */
internal class CloudNavigationProbe(
    private val automation: UiAutomation,
    private val recoverAospSystemUiAnr: () -> Boolean
) {
    fun visible(node: AccessibilityNodeInfo): Boolean {
        return CloudRenderNodes.visible(node)
    }
    fun awaitNode(description: String, find: (AccessibilityNodeInfo) -> List<AccessibilityNodeInfo>): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 90_000L
        while (SystemClock.elapsedRealtime() < deadline) {
            if (recoverAospSystemUiAnr()) continue
            val roots = listOfNotNull(automation.rootInActiveWindow) + automation.windows.mapNotNull { it.root }
            val node = roots.asSequence().flatMap { find(it).asSequence() }.firstOrNull(::visible)
            if (node != null) return node
            SystemClock.sleep(250)
        }
        throw AssertionError("Actual visible panel missing: $description")
    }
    // Module resources are not installed under the host package; accessibility
    // need not resolve their view IDs. Use actual visible labels and touch bounds.
    fun descendants(root: AccessibilityNodeInfo) = CloudRenderNodes.descendants(root)
    fun byText(value: String) = awaitNode(value) {
        descendants(it).filter { n -> n.text?.toString() == value }
    }
    fun byDescription(value: String) = awaitNode(value) {
        descendants(it).filter { n -> n.contentDescription?.toString() == value }
    }
    fun tapAt(x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        for (action in intArrayOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
            val event = android.view.MotionEvent.obtain(time, SystemClock.uptimeMillis(), action,
                x, y, 0)
            try {
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(automation.injectInputEvent(event, true))
            } finally { event.recycle() }
        }
    }
    fun tap(node: AccessibilityNodeInfo) {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        assertTrue(!bounds.isEmpty && node.isVisibleToUser)
        tapAt(bounds.exactCenterX(), bounds.exactCenterY())
    }
}

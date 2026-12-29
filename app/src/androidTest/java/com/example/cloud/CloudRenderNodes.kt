package com.example.cloud

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo

internal object CloudRenderNodes {
    fun visible(node: AccessibilityNodeInfo): Boolean {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        return node.isVisibleToUser && bounds.width() > 1 && bounds.height() > 1
    }

    fun descendants(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = buildList {
        add(root)
        for (i in 0 until root.childCount) root.getChild(i)?.let { addAll(descendants(it)) }
    }

    fun nativeWithDescription(root: View, value: String): View? {
        if (root.contentDescription?.toString() == value) return root
        if (root is android.view.ViewGroup) for (i in 0 until root.childCount) {
            nativeWithDescription(root.getChildAt(i), value)?.let { return it }
        }
        return null
    }
}

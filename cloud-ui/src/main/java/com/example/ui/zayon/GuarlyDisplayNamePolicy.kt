package com.example.ui.zayon

/** Pure validation shared by presentation and controller. */
internal object GuarlyDisplayNamePolicy {
    fun validDisplayName(name: String): Boolean {
        val clean = name.trim()
        if (clean.codePointCount(0, clean.length) !in 2..32) return false
        return clean.codePoints().allMatch { codePoint ->
            Character.getType(codePoint) !in setOf(
                Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.SURROGATE.toInt(),
                Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt()
            )
        }
    }
}

package com.example.license

import android.content.SharedPreferences

/** Durable marker for exactly one prepared permit. The caller owns its
 * GameSpaceLaunchOwnership reservation until commit/rollback has finished. */
internal class GameSpaceDispatchRecord(
    private val prefs: SharedPreferences,
    private val slot: String,
    private val requestId: String
) {
    @Volatile private var markedAt = 0L

    fun record(receipt: String, cost: Int, started: Long): Boolean {
        if (started <= 0L || prefs.getString(slot, null) != requestId ||
            prefs.getBoolean("$slot:sent", false) || prefs.getLong("$slot:dispatch", 0L) != 0L) return false
        // Even a failed commit may update SharedPreferences' in-memory value.
        // Remember our exact timestamp so a pre-dispatch failure can undo it.
        markedAt = started
        return prefs.edit().putString("$slot:receipt", receipt).putInt("$slot:cost", cost)
            .putLong("$slot:dispatch", started).commit()
    }

    /** Only called if Android definitely did not receive the launch intent. */
    fun clearUnsent(): Boolean {
        val timestamp = markedAt
        if (timestamp == 0L || prefs.getString(slot, null) != requestId ||
            prefs.getBoolean("$slot:sent", false) || prefs.getLong("$slot:dispatch", 0L) != timestamp) return true
        // Keep request ID/receipt, just as the previous failed-dispatch path did.
        return prefs.edit().remove("$slot:dispatch").commit()
    }
}

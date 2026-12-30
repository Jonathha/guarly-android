package com.example.license

import android.content.Context
import android.content.pm.PackageManager
import com.example.data.games.ScopedPlaytime

/**
 * Data-only preview of previously recorded game time while the normal online
 * gate is pending. A locally verified signed deadline cannot enable a feature,
 * open a cloud archive, consume credits or override an update decision.
 */
internal data class LocalEntryPreview(
    val deadline: LicenseClient.GrantDeadline,
    val games: List<Game>,
    val totalMinutes: Long
) {
    data class Game(val name: String, val minutes: Long)

    companion object {
        fun read(context: Context): LocalEntryPreview? {
            return runCatching {
                val saved = LicenseStorage.snapshot(context) ?: return@runCatching null
                val deadline = LicenseClient.cachedGrantDeadline(context) ?: return@runCatching null
                val apk = LicenseClient.apkSha256(context)
                val marker = LicenseStorage.matchesFinalPresentation(context, saved, apk)
                if (!LocalEntryPolicy.allow(deadline.remainingMs(), marker,
                        LicenseStorage.snapshot(context) == saved)) return@runCatching null
                val values = ScopedPlaytime.snapshot(context)
                val pm = context.packageManager
                val games = values.entries.filter { it.value > 0 }.sortedByDescending { it.value }
                    .take(3).mapNotNull { (pkg, minutes) ->
                        val info = try { pm.getApplicationInfo(pkg, 0) }
                        catch (_: PackageManager.NameNotFoundException) { return@mapNotNull null }
                        Game(info.loadLabel(pm).toString(), minutes)
                    }
                if (!LocalEntryPolicy.allow(deadline.remainingMs(), marker,
                        LicenseStorage.snapshot(context) == saved)) return@runCatching null
                LocalEntryPreview(deadline, games, values.values.fold(0L) { a, b -> a + minOf(b, Long.MAX_VALUE - a) })
            }.getOrNull()
        }
    }
}

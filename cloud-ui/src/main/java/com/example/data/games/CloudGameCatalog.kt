package com.example.data.games

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import com.example.ui.zayon.gamespace.GameEntry
import java.text.Collator
import java.util.Locale

/** Catalog presentation consumes only the already-observed installed facts.
 * Neither ordering nor labels supply permission, billing or milestone evidence. */
object CloudGameCatalog {
    data class Entry(
        val packageName: String,
        val label: String,
        val playtimeMinutes: Long?,
        val isGameCandidate: Boolean,
        val unavailable: Boolean = false
    )

    /** Preserve each screen's existing classification while making its policy
     * part of the downloaded module. The input list stays untouched. */
    @JvmStatic
    fun project(
        observed: List<PlaytimeCollector.ObservedApp>,
        gameSpace: Boolean,
        locale: Locale
    ): List<Entry> {
        val collator = Collator.getInstance(locale)
        return observed.map { app ->
            val game = app.legacyGameFlag || app.category == ApplicationInfo.CATEGORY_GAME ||
                (!gameSpace && (app.category == null || app.category == ApplicationInfo.CATEGORY_UNDEFINED))
            Entry(app.packageName, app.label, app.playtimeMinutes, game)
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun listLaunchableWithPlaytime(context: Context, packages: Set<String>? = null): List<Entry> =
        project(PlaytimeCollector.observeLaunchable(context, packages, false), false, Locale.getDefault(Locale.Category.FORMAT))

    @JvmStatic
    fun gameSpaceEntries(context: Context): ArrayList<GameEntry> =
        ArrayList(project(PlaytimeCollector.observeLaunchable(context, null, true), true, Locale.getDefault(Locale.Category.FORMAT))
            .map { GameEntry(it.packageName, it.label, displayPlaytime(context, it.playtimeMinutes), it.isGameCandidate) })

    /** No measurement means no numeric claim. A genuine recorded zero is
     * formatted through the same resource as any other measured duration. */
    @JvmStatic
    fun displayPlaytime(context: Context, minutes: Long?): String =
        minutes?.let { CloudPlaytimeFormatter.format(context, it) } ?: "—"

    @JvmStatic
    fun renderIcon(context: Context, packageName: String, sizePx: Int): Bitmap? {
        val icon = PlaytimeCollector.loadIcon(context, packageName) ?: return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && icon is AdaptiveIconDrawable) {
            val overscan = Math.round(sizePx * 0.25f)
            icon.background?.let {
                it.setBounds(-overscan, -overscan, sizePx + overscan, sizePx + overscan)
                it.draw(canvas)
            }
            icon.foreground?.let {
                it.setBounds(-overscan, -overscan, sizePx + overscan, sizePx + overscan)
                it.draw(canvas)
            }
        } else {
            icon.setBounds(0, 0, sizePx, sizePx)
            icon.draw(canvas)
        }
        return bitmap
    }

    @JvmStatic
    fun renderGameSpaceIcon(context: Context, packageName: String, sizePx: Int): Bitmap =
        renderIcon(context, packageName, sizePx)
            ?: Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
}

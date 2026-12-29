package com.example.license

import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.example.R
import com.example.basepatch.BasePatchCoordinator
import com.example.basepatch.BasePatchSlots
import com.example.data.logs.AppLogStore
import java.io.File

/** Explicit, process-pinned presentation slots of the installed OB update notice.
 * Do not replace the APK resource table or allow arbitrary font paths. */
internal object BasePatchFonts {
    internal const val HEADING_ID = BasePatchSlots.HEADING
    internal const val BODY_ID = BasePatchSlots.BODY

    private val loaded = mutableMapOf<String, File>()

    internal fun loadedPatch(id: String): File? = synchronized(loaded) { loaded[id] }

    // Like the native renderer, decode each slot at most once per process.
    // Recreating the notice must not reopen a previously checked path or
    // repeat recovery writes; the next process selects the next generation.
    private val headingFamily: FontFamily by lazy { family(HEADING_ID, R.font.oxanium_bold) }
    private val bodyFamily: FontFamily by lazy { family(BODY_ID, R.font.chakra_petch_semibold) }

    fun heading(): FontFamily = headingFamily
    fun body(): FontFamily = bodyFamily

    private fun family(id: String, embedded: Int): FontFamily {
        val selected = runCatching { BasePatchCoordinator.verifiedDataFile(id) }.getOrNull()
        val patched = selectFont(
            selected = selected,
            decode = { FontFamily(loadTypeface(it)) },
            fallback = { FontFamily(Font(embedded)) },
            accepted = { file ->
                synchronized(loaded) { loaded[id] = file }
                BasePatchCoordinator.reportDataLoaded(id)
            },
            rejected = {
                synchronized(loaded) { loaded.remove(id) }
                BasePatchCoordinator.rejectData(id)
                AppLogStore.warn("update", "Fonte da correção local indisponível; usando a fonte instalada")
            }
        )
        return patched
    }

    internal fun loadTypeface(file: File): Typeface {
        // Builder (API 26+) returns null for malformed/unreadable files instead
        // of silently substituting the Android default, which would falsely
        // mark a patch as loaded. API 24/25 throws if creation fails.
        val result = if (Build.VERSION.SDK_INT >= 26) Typeface.Builder(file).build()
            else Typeface.createFromFile(file)
        return checkNotNull(result) { "Fonte inválida" }.also {
            require(it != Typeface.DEFAULT) { "Fonte não carregada" }
        }
    }

    /** The fallback resource and selection policy are independent of Compose,
     * so a malformed file cannot replace the installed font in the notice. */
    internal fun <T> selectFont(
        selected: File?,
        decode: (File) -> T,
        fallback: () -> T,
        accepted: (File) -> Unit,
        rejected: () -> Unit
    ): T {
        if (selected == null) return fallback()
        val parsed = runCatching { decode(selected) }.getOrElse {
            runCatching(rejected)
            return fallback()
        }
        // A report I/O failure never overrides an already decoded typeface.
        runCatching { accepted(selected) }
        return parsed
    }
}

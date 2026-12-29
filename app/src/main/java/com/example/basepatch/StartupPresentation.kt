package com.example.basepatch

import android.content.Context
import com.example.data.logs.AppLogStore
import java.io.InputStream

/** Only presentation geometry and animation durations; no state, action, message, URL or policy.
 * The embedded JSON is the baseline for this OB. All consumers share a process-pinned snapshot. */
internal class StartupPresentation private constructor(private val values: Map<String, Int>) {
    val updateWidthDp get() = values.getValue("updateWidthDp")
    val updateButtonRadiusDp get() = values.getValue("updateButtonRadiusDp")
    val updateFadeInMs get() = values.getValue("updateFadeInMs")
    val updateFadeOutMs get() = values.getValue("updateFadeOutMs")
    val updateFadeDelayMs get() = values.getValue("updateFadeDelayMs")
    val cloudWidthDp get() = values.getValue("cloudWidthDp")
    val cloudCardRadiusDp get() = values.getValue("cloudCardRadiusDp")
    val cloudProgressMs get() = values.getValue("cloudProgressMs")
    val cloudEntranceMs get() = values.getValue("cloudEntranceMs")
    val sessionButtonRadiusDp get() = values.getValue("sessionButtonRadiusDp")
    val sessionButtonHeightDp get() = values.getValue("sessionButtonHeightDp")
    val offlinePulseMs get() = values.getValue("offlinePulseMs")
    val offlineWaitingMs get() = values.getValue("offlineWaitingMs")
    val neutralWidthDp get() = values.getValue("neutralWidthDp")
    val neutralShowFadeMs get() = values.getValue("neutralShowFadeMs")
    val neutralHideFadeMs get() = values.getValue("neutralHideFadeMs")
    val keyWidthDp get() = values.getValue("keyWidthDp")
    val keyPhaseFadeMs get() = values.getValue("keyPhaseFadeMs")
    val keyCardRadiusDp get() = values.getValue("keyCardRadiusDp")
    val keyButtonRadiusDp get() = values.getValue("keyButtonRadiusDp")
    val keyButtonHeightDp get() = values.getValue("keyButtonHeightDp")
    val keyErrorEnterMs get() = values.getValue("keyErrorEnterMs")
    val keyErrorExitMs get() = values.getValue("keyErrorExitMs")

    val accessMaxWidthDp get() = values.getValue("accessMaxWidthDp")
    val accessCardRadiusDp get() = values.getValue("accessCardRadiusDp")
    val accessNormalCardHeightDp get() = values.getValue("accessNormalCardHeightDp")
    val accessCompactCardHeightDp get() = values.getValue("accessCompactCardHeightDp")
    val accessButtonRadiusDp get() = values.getValue("accessButtonRadiusDp")
    val accessButtonHeightDp get() = values.getValue("accessButtonHeightDp")
    val accessEntranceMs get() = values.getValue("accessEntranceMs")
    val accessSelectionMs get() = values.getValue("accessSelectionMs")

    companion object {
        const val ASSET = "guarly-local/startup-presentation.json"
        const val MIN_BYTES = 20
        const val MAX_BYTES = 8192
        private data class Field(val baseline: Int, val range: IntRange)
        private val legacyFields = linkedMapOf(
            "schema" to Field(2, 1..2),
            "updateWidthDp" to Field(420, 360..560),
            "updateButtonRadiusDp" to Field(16, 8..24),
            "updateFadeInMs" to Field(140, 80..400),
            "updateFadeOutMs" to Field(90, 60..250),
            "updateFadeDelayMs" to Field(90, 0..150),
            "cloudWidthDp" to Field(420, 360..560),
            "cloudCardRadiusDp" to Field(26, 14..36),
            "cloudProgressMs" to Field(220, 100..500),
            "cloudEntranceMs" to Field(220, 100..500),
            "sessionButtonRadiusDp" to Field(14, 8..24),
            "sessionButtonHeightDp" to Field(52, 48..64),
            "offlinePulseMs" to Field(2000, 1000..4000),
            // Visual alpha-pulse duration, never the retry interval.
            "offlineWaitingMs" to Field(900, 500..1800),
            "neutralWidthDp" to Field(420, 360..560),
            "neutralShowFadeMs" to Field(180, 80..400),
            "neutralHideFadeMs" to Field(120, 60..250),
            "keyWidthDp" to Field(420, 360..560),
            "keyPhaseFadeMs" to Field(280, 100..500),
            "keyCardRadiusDp" to Field(26, 14..36),
            "keyButtonRadiusDp" to Field(14, 8..24),
            "keyButtonHeightDp" to Field(52, 48..64),
            "keyErrorEnterMs" to Field(220, 80..500),
            "keyErrorExitMs" to Field(160, 80..500)
        )
        private val accessFields = linkedMapOf(
            "accessMaxWidthDp" to Field(560, 360..560),
            "accessCardRadiusDp" to Field(13, 8..24),
            "accessNormalCardHeightDp" to Field(108, 96..120),
            "accessCompactCardHeightDp" to Field(72, 72..85),
            "accessButtonRadiusDp" to Field(14, 8..24),
            "accessButtonHeightDp" to Field(52, 48..64),
            "accessEntranceMs" to Field(240, 100..500),
            "accessSelectionMs" to Field(150, 80..300)
        )
        private val fields = legacyFields + accessFields
        // Emergency fallback only if the installed asset cannot be read. It
        // preserves the previous built-in visual presentation; no duplicate UI.
        private val emergency = StartupPresentation(fields.mapValues { it.value.baseline })
        private val property = Regex("""[ \t\r\n]*"([A-Za-z][A-Za-z0-9]*)"[ \t\r\n]*:[ \t\r\n]*(0|[1-9][0-9]*)[ \t\r\n]*""")
        @Volatile private var pinned: StartupPresentation? = null

        /** Strict flat JSON, deliberately rejects duplicate keys and lenient
         * JSON syntax as well as wrong types, unknown fields and unsafe values. */
        internal fun parse(bytes: ByteArray): StartupPresentation {
            require(bytes.size in MIN_BYTES..MAX_BYTES && bytes.all { (it.toInt() and 0xff) < 128 })
            val text = bytes.toString(Charsets.US_ASCII).trim(' ', '\t', '\r', '\n')
            require(text.firstOrNull() == '{' && text.lastOrNull() == '}')
            val result = linkedMapOf<String, Int>()
            text.substring(1, text.length - 1).split(',').forEach { token ->
                val match = requireNotNull(property.matchEntire(token))
                val name = match.groupValues[1]
                val range = requireNotNull(fields[name]).range
                val value = requireNotNull(match.groupValues[2].toIntOrNull())
                require(value in range && result.put(name, value) == null)
            }
            val schema = result["schema"]
            require(result.keys == if (schema == 1) legacyFields.keys else fields.keys)
            // The previous schema remains usable with the approved presentation
            // defaults; schema 2 must carry every new field explicitly.
            return StartupPresentation(if (schema == 1) result + accessFields.mapValues { it.value.baseline } else result.toMap())
        }

        internal fun read(input: InputStream): StartupPresentation {
            val buffer = ByteArray(MAX_BYTES + 1)
            var size = 0
            while (size < buffer.size) {
                val n = input.read(buffer, size, buffer.size - size)
                if (n < 0) break
                if (n == 0) {
                    val single = input.read()
                    if (single < 0) break
                    buffer[size++] = single.toByte()
                } else size += n
            }
            require(size <= MAX_BYTES)
            return parse(buffer.copyOf(size))
        }

        /** Call only from post-integrity presentation. The coordinator has
         * already selected and verified the local generation for this process.
         * No network, source path supplied by the module or extra polling. */
        fun current(context: Context): StartupPresentation {
            pinned?.let { return it }
            return synchronized(this) {
                pinned?.let { return@synchronized it }
                val baseline = try {
                    context.assets.open(ASSET).use(::read)
                } catch (failure: Exception) {
                    AppLogStore.warn("basepatch", "Apresentação inicial instalada indisponível; mantendo edição de emergência")
                    emergency
                }
                val patch = BasePatchCoordinator.verifiedDataFile(BasePatchSlots.STARTUP_PRESENTATION)
                val selected = if (patch == null) baseline else try {
                    patch.inputStream().use(::read).also {
                        BasePatchCoordinator.reportDataLoaded(BasePatchSlots.STARTUP_PRESENTATION)
                    }
                } catch (failure: Exception) {
                    BasePatchCoordinator.rejectData(BasePatchSlots.STARTUP_PRESENTATION)
                    baseline
                }
                selected.also { pinned = it }
            }
        }
    }
}

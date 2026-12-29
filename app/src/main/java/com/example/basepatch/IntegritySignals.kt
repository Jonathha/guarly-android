package com.example.basepatch

import android.content.Context
import com.example.data.logs.AppLogStore
import java.io.InputStream

/** A data-only vocabulary supplementing the immutable installed root markers.
 * The existing ROOT_ARTIFACT observation still feeds the existing Worker
 * allowRoot decision; this data cannot remove baseline markers, alter the
 * installed trust verifier, configure license policy or add a local blocker. */
internal class IntegritySignals private constructor(val rootArtifacts: List<String>) {
    internal fun observesRoot(exists: (String) -> Boolean): Boolean {
        val baseline = installedObservation.rootArtifacts
        if (baseline.any(exists)) return true
        // Supplement inspection errors must never introduce a new local
        // environment rejection. Keep the baseline behavior unchanged.
        return rootArtifacts.any { path ->
            path !in baseline && runCatching { exists(path) }.getOrDefault(false)
        }
    }

    companion object {
        const val ASSET = "guarly-local/integrity-signals.json"
        const val MIN_BYTES = 20
        const val MAX_BYTES = 8192
        private const val MAX_MARKERS = 64
        private const val MAX_PATH_LENGTH = 192
        private const val MAX_SEGMENTS = 8
        private val prefixes = listOf("/system/bin/", "/system/xbin/", "/system/app/",
            "/sbin/", "/vendor/bin/", "/product/bin/", "/data/adb/")
        private val segment = Regex("[A-Za-z0-9_.-]+")
        private val token = Regex("""[ \t\r\n]*"(/[A-Za-z0-9_./-]+)"[ \t\r\n]*""")
        private val envelope = Regex("""[ \t\r\n]*\{[ \t\r\n]*(?:"schema"[ \t\r\n]*:[ \t\r\n]*1[ \t\r\n]*,[ \t\r\n]*"rootArtifacts"[ \t\r\n]*:[ \t\r\n]*\[([^\[\]{}]*)\]|"rootArtifacts"[ \t\r\n]*:[ \t\r\n]*\[([^\[\]{}]*)\][ \t\r\n]*,[ \t\r\n]*"schema"[ \t\r\n]*:[ \t\r\n]*1)[ \t\r\n]*\}[ \t\r\n]*""")
        // Preserve the previous installed observation in the exceptional case
        // that the embedded asset cannot be read. No remote bytes are used.
        internal val installedObservation = IntegritySignals(listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su",
            "/product/bin/su", "/system/xbin/daemonsu", "/system/app/Superuser.apk",
            "/data/adb/magisk", "/data/adb/ksu", "/data/adb/ap", "/sbin/.magisk"
        ))
        private val selection = IntegritySignalSelection()

        /** Strict, bounded ASCII JSON for the two registered fields only. */
        internal fun parse(bytes: ByteArray): IntegritySignals {
            require(bytes.size in MIN_BYTES..MAX_BYTES && bytes.all { (it.toInt() and 0xff) < 128 })
            val matched = requireNotNull(envelope.matchEntire(bytes.toString(Charsets.US_ASCII)))
            val contents = (matched.groups[1] ?: matched.groups[2]!!).value
            val tokens = contents.split(',')
            require(tokens.size in 1..MAX_MARKERS)
            val paths = tokens.map { raw ->
                val path = requireNotNull(token.matchEntire(raw)).groupValues[1]
                val segments = path.substring(1).split('/')
                require(path.length <= MAX_PATH_LENGTH && prefixes.any { path.startsWith(it) } &&
                    segments.size in 2..MAX_SEGMENTS &&
                    segments.all { segment.matches(it) && it != "." && it != ".." })
                path
            }
            require(paths.size == paths.toSet().size)
            return IntegritySignals(paths.toList())
        }

        internal fun read(input: InputStream): IntegritySignals {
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

        private fun embedded(context: Context): IntegritySignals = try {
            context.assets.open(ASSET).use(::read)
        } catch (failure: Exception) {
            installedObservation
        }

        /** Initial integrity check must not try to select/fetch a correction
         * or irreversibly pin an early false fallback. */
        fun current(): IntegritySignals = selection.current { installedObservation }

        /** Called exclusively by existing post-integrity coordinator, after
         * a local full signed revision was selected. No network awaited. */
        internal fun prepareAfterIntegrity(context: Context) {
            selection.pin({ embedded(context) }) {
                val patch = BasePatchCoordinator.verifiedDataFile(BasePatchSlots.INTEGRITY_SIGNALS)
                if (patch == null) null else try {
                    patch.inputStream().use(::read).also {
                        BasePatchCoordinator.reportDataLoaded(BasePatchSlots.INTEGRITY_SIGNALS)
                    }
                } catch (failure: Exception) {
                    BasePatchCoordinator.rejectData(BasePatchSlots.INTEGRITY_SIGNALS)
                    AppLogStore.warn("basepatch", "Sinais complementares locais indisponíveis; mantendo OB instalada")
                    null
                }
            }
        }
    }
}

/** Separate bootstrap reads from the single trusted process-pinning action. */
internal class IntegritySignalSelection {
    @Volatile private var pinned: IntegritySignals? = null

    fun current(embedded: () -> IntegritySignals): IntegritySignals = pinned ?: embedded()

    @Synchronized fun pin(embedded: () -> IntegritySignals, verifiedPatch: () -> IntegritySignals?) {
        if (pinned == null) pinned = verifiedPatch() ?: embedded()
    }
}

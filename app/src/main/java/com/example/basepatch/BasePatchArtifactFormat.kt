package com.example.basepatch

import java.io.File

/** A signed object still has to be the declared kind and the actual process ABI.
 * The consumer performs the final native JNI/font parser probe. The
 * startup presentation data uses the same strict parser at staging and consumption. */
internal object BasePatchArtifactFormat {
    fun matches(file: File, entry: BasePatchEntry): Boolean = runCatching {
        if (entry.id == BasePatchSlots.STARTUP_PRESENTATION) {
            if (entry.kind != BasePatchSlots.DATA || entry.abi != BasePatchSlots.ANY) return@runCatching false
            file.inputStream().use { StartupPresentation.read(it) }
            return@runCatching true
        }
        if (entry.id == BasePatchSlots.INTEGRITY_SIGNALS) {
            if (entry.kind != BasePatchSlots.DATA || entry.abi != BasePatchSlots.ANY) return@runCatching false
            file.inputStream().use { IntegritySignals.read(it) }
            return@runCatching true
        }
        val header = ByteArray(if (entry.kind == BasePatchSlots.NATIVE) 20 else 6)
        val count = file.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
            read
        }
        if (count != header.size) return@runCatching false
        if (entry.kind == BasePatchSlots.DATA) {
            header.copyOfRange(0,4).contentEquals(byteArrayOf(0,1,0,0)) &&
                (((header[4].toInt() and 255) shl 8) or (header[5].toInt() and 255)) > 0
        } else {
            val (elfClass,machine) = when (entry.abi) {
                "arm64-v8a" -> 2 to 183
                "armeabi-v7a" -> 1 to 40
                "x86" -> 1 to 3
                "x86_64" -> 2 to 62
                else -> return@runCatching false
            }
            fun u(i: Int) = header[i].toInt() and 255
            fun u16(i: Int) = u(i) or (u(i + 1) shl 8)
            u(0) == 0x7f && u(1) == 'E'.code && u(2) == 'L'.code && u(3) == 'F'.code &&
                u(4) == elfClass && u(5) == 1 && u(6) == 1 && u16(16) == 3 && u16(18) == machine
        }
    }.getOrDefault(false)
}

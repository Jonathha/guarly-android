package com.example.cloud

import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.StringReader
import java.io.File
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Collections

/** Only data labels; no commands, loading or feature flags. Stable host API for the pinned UI. */
object CloudLivePresentation {
    private val mutable = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    val labels: StateFlow<Map<String, Map<String, String>>> = mutable.asStateFlow()
    internal fun publish(value: Map<String, Map<String, String>>) { mutable.value = value }
    internal fun clear() { mutable.value = emptyMap() }
}

internal object CloudPresentationParser {
    const val MAX_BYTES = 131_072
    private val labelKey = Regex("[a-z][a-z0-9_.-]{0,63}")
    private val locales = setOf("pt","en","es","default")

    /** Bounded single read; the exact bytes parsed are the signed descriptor bytes. */
    fun parseFile(file: File, descriptor: CloudPresentationDescriptor): Map<String, Map<String, String>> {
        require(descriptor.bytes in 31..MAX_BYTES.toLong() && file.isFile && file.length() == descriptor.bytes)
        val bytes = file.inputStream().use { input ->
            val bounded = ByteArray(descriptor.bytes.toInt())
            var offset = 0
            while (offset < bounded.size) {
                val count = input.read(bounded,offset,bounded.size-offset)
                require(count > 0)
                offset += count
            }
            require(input.read() == -1)
            bounded
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        require(digest == descriptor.hash)
        return parse(bytes)
    }

    fun parse(bytes: ByteArray): Map<String, Map<String, String>> {
        require(bytes.size in 1..MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        require(!text.startsWith('\uFEFF'))
        JsonReader(StringReader(text)).use { reader ->
            reader.isLenient = false
            reader.beginObject()
            val fields = mutableSetOf<String>()
            var parsed: Map<String, Map<String, String>>? = null
            while (reader.hasNext()) {
                val field = reader.nextName()
                require(fields.add(field))
                when (field) {
                    "schemaVersion" -> require(reader.peek() == JsonToken.NUMBER && reader.nextString() == "1")
                    "labels" -> {
                        val map = linkedMapOf<String, Map<String, String>>()
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val key = reader.nextName()
                            require(labelKey.matches(key) && key !in map && map.size < 256)
                            val translations = linkedMapOf<String,String>()
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val locale = reader.nextName()
                                require(locale in locales && locale !in translations && reader.peek() == JsonToken.STRING)
                                val value = reader.nextString()
                                require(validValue(value))
                                translations[locale] = value
                            }
                            reader.endObject()
                            require(translations.isNotEmpty())
                            map[key] = Collections.unmodifiableMap(translations)
                        }
                        reader.endObject()
                        parsed = Collections.unmodifiableMap(map)
                    }
                    else -> throw IllegalArgumentException("Campo de apresentação desconhecido.")
                }
            }
            reader.endObject()
            require(fields == setOf("schemaVersion","labels") && reader.peek() == JsonToken.END_DOCUMENT)
            return requireNotNull(parsed)
        }
    }

    private fun validValue(value: String): Boolean {
        if (value.length !in 1..120 || value.any { it.isISOControl() }) return false
        var i = 0
        while (i < value.length) {
            val c = value[i++]
            if (c.isHighSurrogate()) {
                if (i >= value.length || !value[i++].isLowSurrogate()) return false
            } else if (c.isLowSurrogate()) return false
        }
        return true
    }
}

/** A mixed update is safe to display only if the current UI executable is byte-identical. */
internal object CloudPresentationPolicy {
    fun compatible(pinnedUiHash: String?, candidateUiHash: String?): Boolean =
        pinnedUiHash != null && candidateUiHash != null && pinnedUiHash == candidateUiHash
}

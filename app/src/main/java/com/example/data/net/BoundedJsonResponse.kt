package com.example.data.net

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** A malformed response, not an offline/temporary authorization result. */
internal class JsonResponseTooLarge : IllegalArgumentException("Resposta do servidor excede o limite permitido.")

/** Bound decoded HTTP response bytes before building a String or parsing JSON.
 * Binary APK/cloud-object transfers keep their existing independent size checks. */
internal object BoundedJsonResponse {
    const val NORMAL_BYTES = 4 * 1024 * 1024
    const val SMALL_BYTES = 64 * 1024

    fun read(stream: InputStream?, maxBytes: Int = NORMAL_BYTES): String {
        require(maxBytes in 1..NORMAL_BYTES)
        if (stream == null) return ""
        return stream.use { input ->
            val buffer = ByteArray(minOf(8192, maxBytes))
            val output = ByteArrayOutputStream(buffer.size)
            var total = 0
            while (true) {
                val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - total + 1))
                if (count < 0) break
                if (count == 0) {
                    // Defensive progress for unusual streams that return zero.
                    val one = input.read()
                    if (one < 0) break
                    if (total == maxBytes) throw JsonResponseTooLarge()
                    output.write(one)
                    total++
                } else {
                    if (count > maxBytes - total) throw JsonResponseTooLarge()
                    output.write(buffer, 0, count)
                    total += count
                }
            }
            String(output.toByteArray(), Charsets.UTF_8)
        }
    }
}

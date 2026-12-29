package com.example.cloud

import android.util.Base64

/** The value returned by the authenticated Worker is device-scoped, not the
 * deployment master secret. It stays in RAM and cannot print its contents. */
class CloudCacheKey private constructor(private var key: ByteArray?) {
    @Synchronized internal fun copyBytes(): ByteArray? = key?.copyOf()
    @Synchronized internal fun clear() { key?.fill(0); key = null }
    override fun toString(): String = "CloudCacheKey(redacted)"
    companion object {
        internal fun decode(value: String?): CloudCacheKey? =
            decodeCloudKey(value)?.let(::CloudCacheKey)
    }
}

/** Strict canonical base64url, exactly 256 bits. */
internal fun decodeCloudKey(value: String?): ByteArray? {
    if (value == null || !value.matches(Regex("[A-Za-z0-9_-]{43}"))) return null
    val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    return runCatching { Base64.decode(value, flags) }.getOrNull()?.takeIf {
        it.size == 32 && Base64.encodeToString(it, flags) == value
    }
}

internal fun CloudModule.encrypted(): Boolean = encryptionVersion == CLOUD_ENCRYPTION_VERSION
internal fun CloudModule.transferSize(): Long = if (encrypted()) CloudCipher.wireSize(bytes) else bytes
internal fun CloudModule.plainProgress(wireReceived: Long): Long =
    if (encrypted()) CloudCipher.plainProgress(bytes, wireReceived) else wireReceived

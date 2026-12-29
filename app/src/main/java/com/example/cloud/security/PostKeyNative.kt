package com.example.cloud.security

/** JNI contract of the independently versioned, authenticated artifact verifier. */
internal object PostKeyNative {
    @JvmStatic external fun inspect(request: ByteArray): ByteArray
}

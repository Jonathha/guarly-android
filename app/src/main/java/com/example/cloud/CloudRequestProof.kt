package com.example.cloud

import android.util.Base64
import com.example.license.DeviceAttestation
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.security.SecureRandom

/** Request-bound possession of the stable attested identity. Never exports key material. */
internal object CloudRequestProof {
    private val random = SecureRandom()
    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
    private fun encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    internal fun canonical(method: String, path: String, grant: String, time: String, nonce: String,
                           range: String, ifRange: String, body: ByteArray): ByteArray =
        listOf("guarly-cloud-proof-v1", method, path, sha256(grant.toByteArray(Charsets.UTF_8)),
            time, nonce, range, ifRange, sha256(body)).joinToString("\n").toByteArray(Charsets.UTF_8)

    // AndroidKeyStore SHA256withECDSA emits ASN.1 DER; WebCrypto expects r||s.
    internal fun p1363(der: ByteArray): ByteArray {
        require(der.size in 8..72)
        var p = 0
        fun next() = der[p++].toInt() and 255
        require(next() == 0x30)
        require(next() == der.size - 2)
        fun integer(): ByteArray {
            require(next() == 0x02)
            val len = next()
            require(len in 1..33 && p + len <= der.size)
            val first = der[p].toInt() and 255
            require(first < 128)
            val offset = if (first == 0 && len > 1) {
                require((der[p + 1].toInt() and 128) != 0)
                1
            } else 0
            val value = der.copyOfRange(p + offset, p + len)
            p += len
            require(value.size <= 32 && value.any { it != 0.toByte() })
            return ByteArray(32).also { value.copyInto(it, 32 - value.size) }
        }
        val r = integer()
        val s = integer()
        require(p == der.size)
        return r + s
    }

    fun apply(connection: HttpURLConnection, method: String, path: String, grant: String,
              range: String = "", ifRange: String = "", body: ByteArray = byteArrayOf(),
              timeSeconds: Long = System.currentTimeMillis() / 1000L,
              signer: (ByteArray) -> ByteArray = DeviceAttestation::signExistingCloudProof) {
        headers(method,path,grant,range,ifRange,body,timeSeconds,signer).forEach { (name,value) ->
            connection.setRequestProperty(name,value)
        }
    }

    fun headers(method: String, path: String, grant: String,
                range: String = "", ifRange: String = "", body: ByteArray = byteArrayOf(),
                timeSeconds: Long = System.currentTimeMillis() / 1000L,
                signer: (ByteArray) -> ByteArray = DeviceAttestation::signExistingCloudProof): Map<String,String> {
        val time = timeSeconds.toString()
        val nonce = encode(ByteArray(16).also(random::nextBytes))
        val signature = try {
            encode(p1363(signer(canonical(method,path,grant,time,nonce,range,ifRange,body))))
        } catch (_: Exception) {
            // Fail closed without revealing an alias, grant, or message in logs.
            throw CloudHttpError(503, "CLOUD_PROOF_UNAVAILABLE")
        }
        return mapOf("X-Guarly-Proof-Time" to time, "X-Guarly-Proof-Nonce" to nonce,
            "X-Guarly-Proof-Signature" to signature)
    }
}

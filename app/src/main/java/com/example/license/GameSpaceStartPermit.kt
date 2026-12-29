package com.example.license

import android.os.SystemClock
import android.util.Base64
import com.example.BuildConfig
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Locale

/**
 * Admission ticket from FF's Worker before the separate dispatch settlement.
 * Only the selected start is authorized; this is NOT a ZyCore permit or an overlay lease.
 */
internal object GameSpaceStartPermit {
    private const val PURPOSE = "ff-game-space-start"
    private const val MAX_LIFETIME_MS = 120_000L
    private val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    private val base64Url = Regex("[A-Za-z0-9_-]+")
    private val keyHashPattern = Regex("[0-9a-f]{64}")
    private val ed25519SpkiPrefix = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00
    )

    internal enum class Rejection { INVALID, CLOCK, EXPIRED }

    internal data class Verification(val admission: Admission?, val rejection: Rejection?)

    internal class Admission private constructor(
        val accountId: Long,
        val deviceId: String,
        val target: String,
        val requestId: String,
        val receipt: String,
        val cost: Int,
        val expiresAt: Long,
        private val elapsedDeadline: Long
    ) {
        fun isUnexpired(): Boolean =
            System.currentTimeMillis() < expiresAt && SystemClock.elapsedRealtime() < elapsedDeadline

        companion object {
            private fun create(
                accountId: Long, deviceId: String, target: String,
                requestId: String, expiresAt: Long, elapsedDeadline: Long, receipt: String, cost: Int
            ) = Admission(accountId, deviceId, target, requestId, receipt, cost, expiresAt, elapsedDeadline)

            internal fun verify(
                token: String, licenseKey: String, accountId: Long,
                deviceId: String, target: String, requestId: String,
                expectedCost: Int = CreditsClient.GAME_SPACE_COST, planDeadline: Long? = null
            ): Verification {
                var rejection = Rejection.INVALID
                val admission = GameSpaceStartPermit.check(
                    token, licenseKey, accountId, deviceId, target, requestId, expectedCost, planDeadline
                ) { rejection = it }?.let {
                    create(accountId, deviceId, target, requestId, it.first, it.second, it.third, expectedCost)
                }
                return Verification(admission, rejection.takeIf { admission == null })
            }
        }
    }

    private fun check(
        token: String,
        licenseKey: String,
        accountId: Long,
        deviceId: String,
        target: String,
        requestId: String,
        expectedCost: Int,
        planDeadline: Long?,
        onRejected: (Rejection) -> Unit
    ): Triple<Long, Long, String>? = runCatching {
        if (token.length !in 32..4096 || accountId <= 0L || deviceId.isBlank() ||
            target.isBlank() || requestId.isBlank() || licenseKey.isBlank()) return null
        val parts = token.split('.')
        if (parts.size != 2 || parts.any { !base64Url.matches(it) }) return null
        val payload = decodeCanonical(parts[0]) ?: return null
        val sig = decodeCanonical(parts[1])?.takeIf { it.size == 64 } ?: return null
        if (!verifyPin(payload, sig)) return null

        val claims = JSONObject(String(payload, StandardCharsets.UTF_8))
        if (claims.exactLong("version") != 1L || claims.opt("purpose") != PURPOSE ||
            claims.exactLong("accountId") != accountId || claims.opt("deviceId") != deviceId ||
            claims.opt("target") != target || claims.opt("requestId") != requestId) return null
        // Legacy permits support the original token price only.
        if (claims.has("cost")) {
            if (claims.exactLong("cost") != expectedCost.toLong()) return null
        } else if (expectedCost != CreditsClient.GAME_SPACE_COST) return null
        val expectedHash = sha256Hex(licenseKey.trim().uppercase(Locale.ROOT))
        val actualHash = claims.opt("keyHash") as? String ?: return null
        if (!keyHashPattern.matches(actualHash) ||
            !MessageDigest.isEqual(
                actualHash.toByteArray(StandardCharsets.US_ASCII),
                expectedHash.toByteArray(StandardCharsets.US_ASCII)
            )) return null
        val issuedAt = claims.exactLong("issuedAt") ?: return null
        val expiresAt = claims.exactLong("expiresAt") ?: return null
        val receipt = claims.optString("receipt")
        if (java.util.UUID.fromString(receipt).toString() != receipt) return null
        // A timing diagnostic applies only after all signed claims were checked.
        // It never grants tolerance or extends the existing expiry.
        val now = System.currentTimeMillis()
        timingRejection(issuedAt, expiresAt, now, planDeadline)?.let {
            onRejected(it)
            return null
        }
        Triple(expiresAt, SystemClock.elapsedRealtime() + (expiresAt - now), receipt)
    }.getOrNull()

    internal fun timingRejection(issuedAt: Long, expiresAt: Long, now: Long, planDeadline: Long? = null): Rejection? = when {
        issuedAt <= 0 || expiresAt <= issuedAt || expiresAt - issuedAt > MAX_LIFETIME_MS ||
            (planDeadline != null && expiresAt > planDeadline) -> Rejection.INVALID
        issuedAt > now -> Rejection.CLOCK
        expiresAt <= now -> Rejection.EXPIRED
        else -> null
    }

    private fun decodeCanonical(value: String): ByteArray? =
        Base64.decode(value, FLAGS).takeIf { Base64.encodeToString(it, FLAGS) == value }

    private fun verifyPin(payload: ByteArray, sig: ByteArray): Boolean {
        val pin = BuildConfig.LICENSE_SIGNING_PUBLIC_KEY
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace(Regex("\\s"), "")
        val der = Base64.decode(pin, Base64.DEFAULT).let {
            when (it.size) {
                32 -> ed25519SpkiPrefix + it
                44 -> it
                else -> return false
            }
        }
        val provider = BouncyCastleProvider()
        val key = KeyFactory.getInstance("Ed25519", provider).generatePublic(X509EncodedKeySpec(der))
        return Signature.getInstance("Ed25519", provider).run {
            initVerify(key)
            update(payload)
            verify(sig)
        }
    }

    private fun JSONObject.exactLong(name: String): Long? = when (val value = opt(name)) {
        is Int -> value.toLong()
        is Long -> value
        else -> null
    }

    private fun sha256Hex(key: String): String {
        val digits = "0123456789abcdef"
        return buildString(64) {
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray(StandardCharsets.UTF_8))
                .forEach { b ->
                    val v = b.toInt() and 0xff
                    append(digits[v ushr 4])
                    append(digits[v and 15])
                }
        }
    }
}

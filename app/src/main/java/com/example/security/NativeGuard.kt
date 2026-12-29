package com.example.security

import java.security.SecureRandom

/**
 * Ponte JNI para as verificações nativas (registradas dinamicamente em JNI_OnLoad).
 *
 * O nativo não devolve um boolean: devolve um cookie que depende de um nonce novo a cada chamada e de uma
 * semente aleatória do processo entregue em [nativeInit]. Forçar o retorno para "verdadeiro" ou repetir um
 * valor capturado não confere; quem hookeia precisa reproduzir a conta a cada chamada. Isso eleva o custo,
 * mas não é prova absoluta: código no próprio processo ainda pode trocar quem consome o resultado. Por isso
 * o Worker segue como autoridade final da autorização.
 */
internal object NativeGuard {
    const val FLAG_UNAVAILABLE = -1
    // Mesmo indicador de divergência do código próprio do app já existente no JNI.
    private const val FLAG_APP_CODE_MISMATCH = 1 shl 8

    class Result(val trusted: Boolean, val flags: Int, val forged: Boolean) {
        val available: Boolean get() = flags != FLAG_UNAVAILABLE
        val confirmedAppCodeMismatch: Boolean
            get() = available && !trusted && flags and FLAG_APP_CODE_MISMATCH != 0
    }

    private val random = SecureRandom()
    private val seed: Long = random.nextLong()

    private val libraryLoaded: Boolean = runCatching {
        System.loadLibrary("integrity_guard")
    }.isSuccess

    // Falha fechada: sem biblioteca ou sem inicialização, nada é considerado confiável.
    // Compatibility may run in Application.attachBaseContext before logs and
    // providers. Loading the library does not start the integrity watchdog;
    // initialize its nonce protocol only when normal integrity evaluation runs.
    private val initialized: Boolean by lazy {
        libraryLoaded && runCatching { nativeInit(seed) }.isSuccess
    }

    /** Avalia o ambiente. Duas chamadas com nonces distintos: um retorno fixo forjado não confere nas duas. */
    fun evaluate(signatureValid: Boolean): Result {
        if (!initialized) return Result(false, FLAG_UNAVAILABLE, false)
        var trusted = signatureValid
        var forged = false
        repeat(2) {
            val nonce = random.nextLong()
            val cookie = runCatching { nativeEvaluate(nonce, signatureValid) }.getOrNull()
            when (cookie) {
                null -> trusted = false
                expectedCookie(seed, nonce, 1L) -> Unit
                expectedCookie(seed, nonce, 0L) -> trusted = false
                else -> { trusted = false; forged = true }
            }
        }
        val flags = runCatching { nativeFlags() }.getOrDefault(FLAG_UNAVAILABLE)
        // A ausência dos indicadores impede confirmar a integridade, mesmo se
        // os dois vereditos anteriores fossem válidos.
        return Result(trusted && flags != FLAG_UNAVAILABLE, flags, forged)
    }

    fun isTrusted(signatureValid: Boolean): Boolean = evaluate(signatureValid).trusted

    internal enum class PlatformCompatibility { INCONCLUSIVE, DECLARED_VIRTUAL }
    /** Compatibility restriction only: neither a failed nor an inconclusive read grants trust. */
    fun platformCompatibility(): PlatformCompatibility =
        if (libraryLoaded && runCatching { nativePlatformCompatibility() }.getOrNull() == 1)
            PlatformCompatibility.DECLARED_VIRTUAL else PlatformCompatibility.INCONCLUSIVE

    // Inert metadata; does not affect local integrity verdicts or server trust.
    private val releaseOb: String? by lazy {
        if (!libraryLoaded) null else runCatching {
            val marker = nativeReleaseOb()
            val prefix = "FF_OB_V1:"
            if (!marker.startsWith(prefix) || !marker.endsWith(':')) return@runCatching null
            val hex = marker.substring(prefix.length, marker.length - 1)
            if (hex.isEmpty() || hex.length > 400 || hex.length % 2 != 0 ||
                hex.any { it !in '0'..'9' && it !in 'a'..'f' }
            ) return@runCatching null
            val bytes = ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                .takeIf { it.codePointCount(0, it.length) in 1..50 }
        }.getOrNull()
    }

    fun releaseObLabel(): String? = releaseOb

    // Mesma conta de integrity_guard.cpp (cookie): SplitMix64 sobre semente, nonce e veredito.
    private val MIX_A = 0xBF58476D1CE4E5B9UL.toLong()
    private val MIX_B = 0x94D049BB133111EBUL.toLong()
    private val SEED_SALT = 0x9E3779B97F4A7C15UL.toLong()
    private val OK_SALT = 0xD1B54A32D192ED03UL.toLong()

    private fun fmix(value: Long): Long {
        var z = value
        z = (z xor (z ushr 30)) * MIX_A
        z = (z xor (z ushr 27)) * MIX_B
        return z xor (z ushr 31)
    }

    internal fun expectedCookie(seed: Long, nonce: Long, ok: Long): Long {
        var h = fmix(seed xor SEED_SALT)
        h = fmix(h xor nonce)
        return fmix(h xor (ok + OK_SALT))
    }

    private external fun nativeInit(seed: Long)
    private external fun nativeEvaluate(nonce: Long, signatureValid: Boolean): Long
    private external fun nativeFlags(): Int
    private external fun nativePlatformCompatibility(): Int
    private external fun nativeReleaseOb(): String
}

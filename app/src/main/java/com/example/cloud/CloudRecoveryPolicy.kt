package com.example.cloud

/** Download recovery does not alter KEY authorization, the signed offer, or its contents. */
internal class CloudAwaitingOffer : Exception("A revisão da atualização ainda não está disponível.")
internal class CloudManifestRejected : Exception("A revisão da atualização não foi confirmada.")
internal class CloudStorageUnavailable(cause: Throwable? = null) :
    java.io.IOException("Não foi possível gravar os arquivos da atualização.", cause)

internal inline fun <T> writeCloudStorage(block: () -> T): T =
    try { block() } catch (failure: CloudStorageUnavailable) { throw failure }
    catch (failure: java.io.IOException) { throw CloudStorageUnavailable(failure) }

internal data class CloudRetryPlan(val delayMs: Long, val refreshOffer: Boolean)

internal object CloudRecoveryPolicy {
    fun retry(failure: Exception, attempt: Int): CloudRetryPlan? {
        require(attempt > 0)
        val ordinaryDelay = when (attempt) { 1 -> 3_000L; 2 -> 10_000L; else -> 30_000L }
        return when (failure) {
            // A temporary outage is recoverable for as long as the existing
            // authorization permits. Reuse the offer where possible, rather
            // than requesting a new device proof for every interrupted chunk.
            is CloudStorageUnavailable -> if (attempt <= 2)
                CloudRetryPlan(if (attempt == 1) 30_000L else 60_000L, false) else null
            is java.io.IOException -> CloudRetryPlan(ordinaryDelay, false)
            // A missing compatible release or a damaged download may need a
            // fresh offer. Bound these retries instead of polling forever.
            is CloudAwaitingOffer -> if (attempt <= 3) CloudRetryPlan(
                when (attempt) { 1 -> 10_000L; 2 -> 30_000L; else -> 60_000L }, true) else null
            is CloudIntegrityError -> if (attempt <= 2) CloudRetryPlan(30_000L, true) else null
            is CloudHttpError -> when {
                failure.status == 416 || CloudSignalPolicy.renew(failure.status, failure.code) ->
                    if (attempt <= 2) CloudRetryPlan(ordinaryDelay, true) else null
                failure.status in setOf(408, 425, 429) || failure.status >= 500 ->
                    CloudRetryPlan(ordinaryDelay, false)
                else -> null
            }
            // Invalid manifests, definitive authorization denials and unknown
            // persistent failures are never retried as ordinary connection loss.
            else -> null
        }
    }

    fun waitingMessage(failure: Exception, retry: CloudRetryPlan?): String =
        when {
            failure is CloudStorageUnavailable ->
                "Aguardando espaço e armazenamento disponíveis para continuar."
            retry != null -> "A preparação continua automaticamente quando possível."
            else -> "Você pode continuar agora ou na próxima abertura."
        }
}

/** Byte progress counts the actual retained prefix of all unique objects.
 * A complete byte count is not proof of authenticity: only verified immutable
 * objects increment the completed module count. */
internal class CloudTransferProgress(
    manifest: CloudManifest,
    verified: Set<String>,
    partialBytes: Map<String, Long>
) {
    private val modules = manifest.transferObjects()
    private val expected = modules.associate { it.hash to it.bytes }
    private val verifiedHashes = verified.toMutableSet()
    private val received = expected.mapValues { (hash, size) ->
        if (hash in verifiedHashes) size else (partialBytes[hash] ?: 0L).takeIf { it in 0..size } ?: 0L
    }.toMutableMap()
    val total: Int get() = modules.size
    val totalBytes: Long get() = expected.values.sum()
    val completed: Int get() = modules.count { it.hash in verifiedHashes }
    val bytes: Long get() = received.values.sum()

    fun hasVerified(hash: String): Boolean = hash in verifiedHashes

    fun update(hash: String, bytes: Long) {
        val size = requireNotNull(expected[hash])
        require(bytes in 0..size)
        if (!hasVerified(hash)) received[hash] = bytes
    }

    fun recheckIncomplete(hash: String, retainedBytes: Long) {
        val size = requireNotNull(expected[hash])
        verifiedHashes -= hash
        received[hash] = retainedBytes.takeIf { it in 0..size } ?: 0L
    }

    fun complete(hash: String) {
        received[hash] = requireNotNull(expected[hash])
        verifiedHashes += hash
    }
}

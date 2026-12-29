package com.example.basepatch

import com.example.cloud.CloudHttpError
import com.example.cloud.CloudIntegrityError
import com.example.cloud.CloudStorageUnavailable
import java.io.IOException

internal enum class BasePatchResult { CURRENT, STAGED, UNAVAILABLE, HELD, REJECTED }

/** One transfer/check cycle. No native code is loaded here. */
internal class BasePatchSynchronizer(
    private val installation: BasePatchInstallation,
    private val store: BasePatchStore,
    private val transport: BasePatchTransport = BasePatchTransport(installation),
    private val decode: (String, BasePatchInstallation) -> BasePatchManifest =
        { token, base -> BasePatchManifest.verify(token, base) }
) {
    fun refresh(pinnedRevision: String?, stillCurrent: () -> Boolean, integrity: () -> Boolean): BasePatchResult {
        if (!stillCurrent()) throw BasePatchStale()
        val advertised = store.advertisedRevision()
        var offer = transport.manifest(advertised)
        if (offer.status == "current") {
            if (advertised != null && offer.revisionId == advertised &&
                store.advertisedRevision() == advertised) return BasePatchResult.CURRENT
            // Catalogue changed/corrupted in flight. Do not suppress repair by
            // accepting a head whose objects are no longer locally confirmed.
            offer = transport.manifest(null)
        }
        var superseded = 0
        while (true) {
            if (!stillCurrent()) throw BasePatchStale()
            if (offer.status == "unavailable") return BasePatchResult.UNAVAILABLE
            require(offer.status == "available")
            val m = decode(requireNotNull(offer.manifestToken),installation)
            require(m.revisionId == offer.revisionId)
            if (!store.canStage(m)) return BasePatchResult.HELD
            store.beginTransfer(m)
            try {
                // An unchanged bundled component is already available. A
                // verified immutable object with the same hash is reused even
                // when a newer manifest aliases it under another font slot.
                for (entry in m.applicable.filter(BasePatchEntry::changed).distinctBy(BasePatchEntry::sha256)) {
                    if (!stillCurrent()) throw BasePatchStale()
                    transport.fetch(m,entry,store,stillCurrent)
                }
            } catch (failure: BasePatchIncompatibleArtifact) {
                store.rejectCandidate(m,failure.sha256)
                return BasePatchResult.REJECTED
            } catch (failure: CloudHttpError) {
                // A publish may replace the head while bytes are in flight.
                // Keep completed objects and partials and obtain the new
                // immutable signed offer. Retry a reset Range without using
                // stale or incomplete bytes as authority.
                if (failure.status in setOf(404,409,416) && superseded++ < 2) {
                    offer = transport.manifest(null)
                    continue
                }
                throw failure
            }
            if (!stillCurrent()) throw BasePatchStale()
            val head = transport.manifest(m.revisionId)
            if (head.confirms(m)) {
                if (!stillCurrent() || !integrity() || !stillCurrent()) throw BasePatchStale()
                store.stageVerified(m)
                // Optional cleanup cannot turn a successfully staged, signed
                // generation into a reported failure.
                runCatching { store.collectGarbage(pinnedRevision) }
                return BasePatchResult.STAGED
            }
            if (head.status == "available" && superseded++ < 2) {
                offer = head
                continue
            }
            return BasePatchResult.UNAVAILABLE
        }
    }
}

/** Bounded recovery in the current process. Routine polling is separate and
 * foreground-only. A signature/schema/format/authorization failure is not an
 * ordinary connection interruption. */
internal object BasePatchRetryPolicy {
    fun delayMs(failure: Exception, attempt: Int): Long? {
        require(attempt > 0)
        return when (failure) {
            is CloudStorageUnavailable -> if (attempt <= 2) {
                if (attempt == 1) 30_000L else 60_000L
            } else null
            is IOException -> when (attempt) { 1 -> 3_000L; 2 -> 10_000L; 3 -> 30_000L; else -> null }
            is CloudHttpError -> when {
                // Public local-object endpoint has a separate soft one-minute
                // quota. Respect its retry interval instead of consuming all
                // attempts inside the same window.
                failure.status == 429 && failure.code == "LOCAL_OBJECT_BUSY" ->
                    if (attempt <= 2) 60_000L else null
                failure.status in setOf(408,425,429) || failure.status >= 500 ->
                    when (attempt) { 1 -> 3_000L; 2 -> 10_000L; 3 -> 30_000L; else -> null }
                else -> null
            }
            is CloudIntegrityError -> if (attempt == 1) 30_000L else null
            else -> null
        }
    }
}

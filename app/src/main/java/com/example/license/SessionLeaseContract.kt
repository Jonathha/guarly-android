package com.example.license

/** Signed, negotiated session metadata. The legacy 15-minute contract remains independent. */
internal data class SessionLeaseContract(
    val protocol: Int, val phase: Phase, val sessionId: String, val revision: String,
    val issuedAt: Long, val renewAt: Long, val expiresAt: Long
) {
    enum class Phase { PROVISIONAL, DEFINITIVE }
    companion object {
        const val VERSION = 2
        const val RENEW_MS = 30 * 60_000L
        const val TTL_MS = 31 * 60_000L
        private val sessionPattern = Regex("[0-9a-f]{64}")
        private val revisionPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
        fun create(protocol: Int, phase: String, sessionId: String, revision: String,
                   issuedAt: Long, renewAt: Long, expiresAt: Long): SessionLeaseContract? {
            val parsed = when (phase) {
                "provisional" -> Phase.PROVISIONAL
                "definitive" -> Phase.DEFINITIVE
                else -> return null
            }
            if (protocol != VERSION || !sessionPattern.matches(sessionId) || !revisionPattern.matches(revision) ||
                issuedAt <= 0 || issuedAt > Long.MAX_VALUE - TTL_MS ||
                renewAt != issuedAt + RENEW_MS || expiresAt <= issuedAt || expiresAt > issuedAt + TTL_MS) return null
            return SessionLeaseContract(protocol, parsed, sessionId, revision, issuedAt, renewAt, expiresAt)
        }
    }
    fun renewalDelay(elapsedNow: Long, effectiveWall: Long, effectiveElapsed: Long, remaining: Long): Long =
        minOf(effectiveElapsed-(effectiveWall-renewAt)-elapsedNow, remaining).coerceAtLeast(1L)

    fun matches(id: String, revision: String?) = sessionId == id && this.revision == revision
    fun confirms(previous: SessionLeaseContract) = phase == Phase.DEFINITIVE && previous.phase == Phase.PROVISIONAL &&
        matches(previous.sessionId, previous.revision) && issuedAt == previous.issuedAt &&
        renewAt == previous.renewAt && expiresAt == previous.expiresAt
    fun renews(previous: SessionLeaseContract) = phase == Phase.DEFINITIVE && previous.phase == Phase.DEFINITIVE &&
        matches(previous.sessionId, previous.revision) && issuedAt >= previous.renewAt &&
        issuedAt < previous.expiresAt
}

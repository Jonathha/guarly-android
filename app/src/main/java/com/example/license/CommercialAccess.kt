package com.example.license

import org.json.JSONObject

/** Commercial entitlement is distinct from the KEY's cryptographic validity.
 * Only decode this from the already verified Ed25519 license payload. */
enum class CommercialAccess {
    ACTIVE, TRIAL_EXHAUSTED, PLAN_EXPIRED, UNAVAILABLE;

    internal val requiresPurchase: Boolean get() = this != ACTIVE && this != UNAVAILABLE

    /** A confirmed KEY is not necessarily a released commercial session. */
    internal fun acceptedDiagnostic(provisional: Boolean): String = when (this) {
        ACTIVE -> if (provisional) "KEY confirmada; verificando integridade" else "Sessão confirmada"
        TRIAL_EXHAUSTED -> "KEY confirmada; período gratuito encerrado"
        PLAN_EXPIRED -> "KEY confirmada; plano expirado"
        UNAVAILABLE -> "KEY confirmada; acesso comercial não confirmado"
    }
}

internal data class CommercialDecision(val access: CommercialAccess, val planEndsAt: Long? = null) {
    companion object {
        fun fromVerifiedPayload(payload: JSONObject, now: Long): CommercialDecision {
            val kind = when (payload.opt("commercialAccess")) {
                "active" -> CommercialAccess.ACTIVE
                "trial_exhausted" -> CommercialAccess.TRIAL_EXHAUSTED
                "plan_expired" -> CommercialAccess.PLAN_EXPIRED
                else -> CommercialAccess.UNAVAILABLE
            }
            val timestamp = (payload.opt("timestamp") as? Number)?.toString()?.toLongOrNull()
                ?.takeIf { it > 0L } ?: return CommercialDecision(CommercialAccess.UNAVAILABLE)
            if (!payload.has("commercialPlanEndsAt")) return CommercialDecision(CommercialAccess.UNAVAILABLE)
            val raw = payload.opt("commercialPlanEndsAt")
            val until = when (raw) {
                null, JSONObject.NULL -> null
                is Number -> raw.toString().toLongOrNull()?.takeIf { it > 0L }
                    ?: return CommercialDecision(CommercialAccess.UNAVAILABLE)
                else -> return CommercialDecision(CommercialAccess.UNAVAILABLE)
            }
            // Expiry by the local clock never invents a paid/free verdict.
            // Instead request signed confirmation from the Worker; KEY remains valid.
            if (kind == CommercialAccess.ACTIVE && until != null && until <= now)
                return CommercialDecision(CommercialAccess.UNAVAILABLE)
            if (kind == CommercialAccess.PLAN_EXPIRED &&
                (until == null || until > timestamp))
                return CommercialDecision(CommercialAccess.UNAVAILABLE)
            if (kind == CommercialAccess.TRIAL_EXHAUSTED && until != null)
                return CommercialDecision(CommercialAccess.UNAVAILABLE)
            return CommercialDecision(kind, until)
        }

        fun needsFreshVerification(status: Int, code: String): Boolean =
            (status == 402 && code == "COMMERCIAL_ACCESS_REQUIRED") ||
                (status == 503 && code == "COMMERCIAL_ACCESS_UNAVAILABLE")
    }
}

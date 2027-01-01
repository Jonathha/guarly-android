package com.example.ui.zayon

/** UI-only snapshot; no request, grant, or billing-operation state. */
internal data class HomeWalletView(
    val ok: Boolean,
    val balance: Int?,
    val maxBalance: Int?,
    val lifetimePlan: Boolean,
    val timed: Boolean,
    val planEndsAt: Long?,
    val hasAccount: Boolean,
    val displayName: String?
)

internal const val HOME_PLAN_DAY_MS = 86_400_000L

internal fun homeTimedPlanRemaining(cached: HomeWalletView?, nowMillis: Long): Long? {
    if (cached?.ok != true || cached.balance == null || !cached.timed) return null
    val deadline = cached.planEndsAt ?: return null
    return if (deadline > nowMillis) deadline - nowMillis else null
}

/** Delay until the displayed day count changes or this confirmed benefit ends. */
internal fun nextHomePlanRefresh(cached: HomeWalletView?, nowMillis: Long): Long? =
    homeTimedPlanRemaining(cached, nowMillis)?.let { (it - 1) % HOME_PLAN_DAY_MS + 1 }

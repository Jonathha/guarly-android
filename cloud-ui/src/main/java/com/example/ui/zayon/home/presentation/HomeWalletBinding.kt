package com.example.ui.zayon

import android.content.Context
import android.view.View
import android.widget.TextView
import com.example.guarly.cloud.resources.R
import com.example.license.CreditsClient

private const val HOME_PLAN_DAY_MS = 86_400_000L

private fun homeTimedPlanRemaining(cached: CreditsClient.Result?, nowMillis: Long): Long? {
    if (cached?.ok != true || cached.balance == null || !cached.timed) return null
    val deadline = cached.planEndsAt ?: return null
    return if (deadline > nowMillis) deadline - nowMillis else null
}

/** Delay until the displayed day count changes or this confirmed benefit ends. */
internal fun nextHomePlanRefresh(cached: CreditsClient.Result?, nowMillis: Long): Long? =
    homeTimedPlanRemaining(cached, nowMillis)?.let { (it - 1) % HOME_PLAN_DAY_MS + 1 }

internal fun bindHomeTokens(
    context: Context,
    root: View,
    cached: CreditsClient.Result?,
    nowMillis: Long = System.currentTimeMillis(),
    onRefreshCredits: () -> Unit
) {
    val valueView = root.findViewById<TextView>(R.id.home_token_value)
    val maxView = root.findViewById<TextView>(R.id.home_token_max)
    val labelView = root.findViewById<TextView>(R.id.home_token_label)
    val barView = root.findViewById<com.example.ui.zayon.BarView>(R.id.home_token_bar)
    // Sem plano premium/billing no FF: o selo premium do Zayon fica oculto.
    root.findViewById<View>(R.id.home_token_premium)?.visibility = View.GONE

    val balance = cached?.balance
    val lifetime = cached?.ok == true && balance != null &&
        cached.accessPlan == CreditsClient.Plan.INFINITE
    val remaining = homeTimedPlanRemaining(cached, nowMillis)
    val unlimited = lifetime || remaining != null
    val showMeter = cached?.accountId == null && !unlimited
    maxView?.visibility = if (showMeter) View.VISIBLE else View.GONE
    barView?.visibility = if (showMeter) View.VISIBLE else View.GONE
    val maxBalance = cached?.maxBalance
    if (unlimited) {
        valueView?.text = context.getString(R.string.hm_token_unlimited)
        maxView?.text = "—"
        labelView?.text = when {
            lifetime -> context.getString(R.string.hm_plan_lifetime)
            remaining != null && remaining > HOME_PLAN_DAY_MS ->
                context.getString(R.string.hm_plan_days_fmt, (remaining - 1) / HOME_PLAN_DAY_MS + 1)
            else -> context.getString(R.string.hm_plan_last_day)
        }
        barView?.setFraction(0f)
    } else if (balance == null) {
        valueView?.text = "—"
        maxView?.text = "—"
        labelView?.text = context.getString(R.string.hm_token_checking)
        barView?.setFraction(0f)
    } else {
        valueView?.text = balance.toString()
        maxView?.text = if (maxBalance != null) "/ $maxBalance" else "—"
        labelView?.text = context.getString(R.string.hm_token_label)
        val fraction = if (maxBalance != null && maxBalance > 0) {
            (balance.toFloat() / maxBalance.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        barView?.setFraction(fraction)
    }
    // A consulta abre a carteira sem iniciar outra inspeção.
    root.findViewById<View>(R.id.home_token_add)?.setOnClickListener { onRefreshCredits() }
    (labelView?.parent as? View)?.setOnClickListener { onRefreshCredits() }
}

package com.example.ui.zayon

import com.example.license.CreditsClient

/** Copy only fields that the existing visual account and token bar actually display. */
internal fun CreditsClient.Result?.toHomeWalletView(): HomeWalletView? = this?.let {
    HomeWalletView(
        ok = it.ok,
        balance = it.balance,
        maxBalance = it.maxBalance,
        lifetimePlan = it.accessPlan == CreditsClient.Plan.INFINITE,
        timed = it.timed,
        planEndsAt = it.planEndsAt,
        hasAccount = it.accountId != null,
        displayName = it.displayName
    )
}

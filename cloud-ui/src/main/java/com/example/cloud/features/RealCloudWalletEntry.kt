package com.example.cloud.features

import android.app.Activity
import com.example.cloud.ui.CloudWalletEntry
import com.example.license.CreditsClient

import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.ui.zayon.TokenBalanceSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opening the sheet observes the verified wallet. Only an explicit refresh requests a new proof. */
class RealCloudWalletEntry : CloudWalletEntry {
    override fun showLow(activity: Activity, balance: Int, cost: Int, maximum: Int,
                         action: String, done: String, onDone: Runnable) {
        TokenBalanceSheet.x(activity, balance, cost, maximum, action, done, onDone)
    }

    override fun dismiss(activity: ComponentActivity) {
        val sheet = TokenBalanceSheet.c0?.get() as? TokenBalanceSheet ?: return
        if (sheet.wallet && sheet.b === activity && sheet.l.isShowing) sheet.l.dismiss()
    }

    override fun show(activity: ComponentActivity) {
        if (TokenBalanceSheet.f(activity)) return
        var refresh: Job? = null
        val sheet = TokenBalanceSheet.wallet(activity) {
            if (refresh?.isActive != true) {
                refresh = activity.lifecycleScope.launch(Dispatchers.IO) {
                    CreditsClient.fetchBalance(activity.applicationContext)
                }
            }
        }
        if (sheet.H) return
        val observer = activity.lifecycleScope.launch {
            CreditsClient.cacheUpdates.collectLatest {
                val wallet = withContext(Dispatchers.IO) { CreditsClient.readCached(activity) }
                sheet.showWalletBalance(wallet?.balance, wallet?.unlimited == true)
                val endsAt = wallet?.planEndsAt
                if (wallet?.unlimited == true && endsAt != null) {
                    kotlinx.coroutines.delay(endsAt - System.currentTimeMillis())
                    sheet.showWalletBalance(wallet.balance, false)
                }
            }
        }
        sheet.onWalletDismiss = Runnable { observer.cancel() }
    }
}

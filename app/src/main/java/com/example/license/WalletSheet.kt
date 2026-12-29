package com.example.license

import android.app.Activity
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.example.cloud.ui.CloudUiRuntime
import com.example.cloud.ui.CloudWalletEntry
import com.example.data.logs.AppLogStore

/** Native admission can request the wallet presentation; the presentation lives only in the pinned cloud module. */
object WalletSheet {
    private var entry: CloudWalletEntry? = null

    private fun getEntry(): CloudWalletEntry =
        CloudUiRuntime.createFeature("com.example.cloud.features.RealCloudWalletEntry",
            CloudWalletEntry::class.java).also { entry = it }

    private inline fun present(activity: Activity, action: () -> Unit) {
        if (activity.isDestroyed || activity.isFinishing) return
        try {
            action()
        } catch (error: Exception) {
            unavailable(activity, error)
        } catch (error: LinkageError) {
            unavailable(activity, error)
        }
    }

    private fun unavailable(activity: Activity, error: Throwable) {
        AppLogStore.error("cloud", "Não foi possível abrir a carteira", error)
        Toast.makeText(activity, "Carteira indisponível. Tente novamente.", Toast.LENGTH_LONG).show()
    }

    fun show(activity: ComponentActivity) = present(activity) { getEntry().show(activity) }

    @JvmStatic
    fun showLow(activity: Activity, balance: Int, cost: Int, maximum: Int,
                action: String, done: String, onDone: Runnable) =
        present(activity) { getEntry().showLow(activity, balance, cost, maximum, action, done, onDone) }

    fun dismiss(activity: ComponentActivity) {
        try {
            entry?.dismiss(activity)
        } catch (error: Exception) {
            AppLogStore.error("cloud", "Falha ao fechar a carteira", error)
        } catch (error: LinkageError) {
            AppLogStore.error("cloud", "Falha ao fechar a carteira", error)
        }
    }
}

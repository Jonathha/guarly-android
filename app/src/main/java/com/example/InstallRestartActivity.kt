package com.example

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import com.example.cloud.CloudUpdateCoordinator
import com.example.cloud.ui.CloudUiRuntime
import com.example.license.GameSpaceSession
import com.zayon.optimize.overlay.OverlayService
import com.zayon.optimize.overlay.PanelAttempt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Private foreground handoff. No credentials, executable paths or target PIDs cross processes. */
class InstallRestartActivity : Activity() {
    companion object {
        private const val HANDOFF_MS = 5_000L
        private const val OWNER = "owner"
        private const val READY = "ready"
        private const val UNTIL = "until"

        private fun eligible(activity: MainActivity, id: String, session: Long) =
            !activity.isFinishing && !activity.isDestroyed && !activity.isChangingConfigurations &&
                !activity.hasPendingActivationRequest() && !CloudUiRuntime.hasDrawn &&
                !OverlayService.recoveryBusy() && PanelAttempt.current == null &&
                GameSpaceSession.activityAccess(session) &&
                CloudUpdateCoordinator.activeRevision(activity.applicationContext)?.revisionId == id

        internal suspend fun canOfferRestart(activity: MainActivity, id: String): Boolean {
            val session = GameSpaceSession.activityRevision()
            if (!CloudUpdateCoordinator.stagedFirst(id) || !eligible(activity, id, session) ||
                activity.isInMultiWindowMode) return false
            val noRecovery = withContext(Dispatchers.IO) {
                runCatching {
                    !OverlayService.hasPendingRecovery(activity.applicationContext) &&
                        !com.example.ui.zayon.DisplayResolutionApplier.needsRecovery(activity.applicationContext) &&
                        CloudUpdateCoordinator.canOfferFirstRestart(activity.applicationContext, id)
                }.getOrDefault(false)
            }
            return noRecovery && CloudUpdateCoordinator.stagedFirst(id) && eligible(activity, id, session) &&
                !activity.isInMultiWindowMode
        }

        internal suspend fun tryRestart(activity: MainActivity, id: String) {
            val app = activity.applicationContext
            val session = GameSpaceSession.activityRevision()
            fun safe() = eligible(activity, id, session)

            if (!CloudUpdateCoordinator.stagedFirst(id) || !safe() ||
                !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                !activity.hasWindowFocus() || activity.isInMultiWindowMode) return
            val reserved = withContext(Dispatchers.IO) {
                runCatching {
                    !OverlayService.hasPendingRecovery(app) &&
                        !com.example.ui.zayon.DisplayResolutionApplier.needsRecovery(app) &&
                        CloudUpdateCoordinator.reserveFirstRestart(app, id)
                }.getOrDefault(false)
            }
            if (!reserved || !safe() || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                !activity.hasWindowFocus() || activity.isInMultiWindowMode) return

            val ready = CompletableDeferred<Unit>()
            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                    if (resultCode == 1) ready.complete(Unit)
                }
            }
            val intent = Intent(activity, InstallRestartActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtras(Bundle().apply {
                    putBinder(OWNER, Binder())
                    putParcelable(READY, receiver)
                    putLong(UNTIL, SystemClock.elapsedRealtime() + HANDOFF_MS)
                })
            }
            try {
                activity.startActivity(intent)
            } catch (_: RuntimeException) {
                return // The verified selection can still open normally.
            }
            if (withTimeoutOrNull(HANDOFF_MS) { ready.await() } != null && safe()) {
                Process.killProcess(Process.myPid())
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var sent = false
    private var owner: IBinder? = null
    private val death = IBinder.DeathRecipient {
        main.post {
            if (sent && !isFinishing && !isDestroyed && hasWindowFocus()) {
                try {
                    startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
                } catch (_: RuntimeException) {
                    // A normal launcher entry revalidates the persisted KEY and selected trial.
                }
            }
            finish()
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val remaining = intent.getLongExtra(UNTIL, 0L) - SystemClock.elapsedRealtime()
        val binder = intent.extras?.getBinder(OWNER)
        if (state != null || remaining !in 1L..HANDOFF_MS || binder == null || binder is Binder) {
            finish()
            return
        }
        owner = binder
        try {
            binder.linkToDeath(death, 0)
        } catch (_: android.os.RemoteException) {
            finish()
            return
        }
        main.postDelayed({ finish() }, remaining)
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused && !sent && !isFinishing && owner?.isBinderAlive == true) {
            sent = true
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<ResultReceiver>(READY)?.send(1, null)
        }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        runCatching { owner?.unlinkToDeath(death, 0) }
        super.onDestroy()
    }
}
